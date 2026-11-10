package fr.bfb.location.application.service;

import fr.bfb.location.application.port.entree.DonneesVehicule;
import fr.bfb.location.application.port.entree.VehiculeUseCases;
import fr.bfb.location.application.port.sortie.ContratRepository;
import fr.bfb.location.application.port.sortie.Horloge;
import fr.bfb.location.application.port.sortie.VehiculeRepository;
import fr.bfb.location.domain.commun.ConflitException;
import fr.bfb.location.domain.commun.IntrouvableException;
import fr.bfb.location.domain.commun.RegleMetierException;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.DisponibiliteVehicule;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.contrat.Periode;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Immatriculation;
import fr.bfb.location.domain.vehicule.Vehicule;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Cas d'usage des véhicules : gestion du parc, pannes et recherche de disponibilités. */
public class VehiculeService implements VehiculeUseCases {

    static final String MOTIF_PANNE_AVANT_DEPART = "Véhicule déclaré en panne avant le début de la location";
    static final String MOTIF_PANNE_PENDANT_LOCATION = "Véhicule déclaré en panne pendant la location";

    private final VehiculeRepository vehicules;
    private final ContratRepository contrats;
    private final Horloge horloge;

    public VehiculeService(VehiculeRepository vehicules, ContratRepository contrats, Horloge horloge) {
        this.vehicules = vehicules;
        this.contrats = contrats;
        this.horloge = horloge;
    }

    @Override
    public Vehicule creer(DonneesVehicule donnees) {
        Vehicule vehicule = Vehicule.creer(donnees.marque(), donnees.modele(), donnees.motorisation(),
                donnees.couleur(), new Immatriculation(donnees.immatriculation()), donnees.dateAcquisition(),
                horloge.aujourdhui());
        verifierUnicite(vehicule);
        return vehicules.enregistrer(vehicule);
    }

    @Override
    public Vehicule modifier(VehiculeId id, DonneesVehicule donnees) {
        Vehicule vehicule = trouver(id);
        vehicule.modifier(donnees.marque(), donnees.modele(), donnees.motorisation(), donnees.couleur(),
                new Immatriculation(donnees.immatriculation()), donnees.dateAcquisition(), horloge.aujourdhui());
        verifierUnicite(vehicule);
        return vehicules.enregistrer(vehicule);
    }

    @Override
    public Vehicule trouver(VehiculeId id) {
        return vehicules.trouverParId(id).orElseThrow(() -> introuvable(id));
    }

    @Override
    public List<Vehicule> lister(EtatVehicule etat) {
        return etat == null ? vehicules.listerTous() : vehicules.listerParEtat(etat);
    }

    @Override
    public List<Vehicule> listerLouables(Periode periode) {
        LocalDate aujourdhui = horloge.aujourdhui();
        // On charge tous les contrats actifs en une seule requête, puis on les range par véhicule.
        Map<VehiculeId, List<Contrat>> contratsParVehicule = contrats.listerActifs().stream()
                .collect(Collectors.groupingBy(Contrat::vehiculeId));
        return vehicules.listerTous().stream()
                .filter(vehicule -> DisponibiliteVehicule.estLouable(vehicule, periode,
                        contratsParVehicule.getOrDefault(vehicule.id(), List.of()), aujourdhui))
                .toList();
    }

    /**
     * Règle du sujet : « si un véhicule est déclaré en panne, les contrats associés qui seraient
     * en attente doivent être annulés automatiquement ».
     *
     * <p>Règle proposée en complément : si la panne survient <em>pendant</em> une location, le
     * contrat en cours (ou en retard) est clôturé à la date du jour, puisque le client ne peut
     * plus utiliser le véhicule. Ainsi un véhicule en panne n'a jamais de contrat actif.</p>
     *
     * <p>Le véhicule et ses contrats sont modifiés dans la même transaction : soit tout est
     * enregistré, soit rien ne l'est.</p>
     */
    @Override
    public ResultatPanne declarerEnPanne(VehiculeId id) {
        Vehicule vehicule = vehicules.trouverParIdAvecVerrou(id).orElseThrow(() -> introuvable(id));
        vehicule.declarerEnPanne();
        vehicules.enregistrer(vehicule);

        LocalDate aujourdhui = horloge.aujourdhui();
        List<Contrat> annules = new ArrayList<>();
        List<Contrat> interrompus = new ArrayList<>();
        for (Contrat contrat : contrats.listerActifsDuVehicule(id)) {
            if (contrat.etat() == EtatContrat.EN_ATTENTE) {
                contrat.annuler(MOTIF_PANNE_AVANT_DEPART);
                annules.add(contrats.enregistrer(contrat));
            } else {
                contrat.terminer(aujourdhui, MOTIF_PANNE_PENDANT_LOCATION);
                interrompus.add(contrats.enregistrer(contrat));
            }
        }
        return new ResultatPanne(vehicule, annules, interrompus);
    }

    @Override
    public Vehicule remettreEnService(VehiculeId id) {
        Vehicule vehicule = vehicules.trouverParIdAvecVerrou(id).orElseThrow(() -> introuvable(id));
        vehicule.remettreEnService();
        return vehicules.enregistrer(vehicule);
    }

    @Override
    public void supprimer(VehiculeId id) {
        Vehicule vehicule = trouver(id);
        if (contrats.existePourVehicule(id)) {
            throw new RegleMetierException("VEHICULE_AVEC_CONTRATS",
                    "Le véhicule " + vehicule.immatriculation() + " possède des contrats : il ne peut pas être supprimé.");
        }
        vehicules.supprimer(id);
    }

    /** Règle du sujet : « un véhicule doit être unique (par son numéro d'immatriculation) ». */
    private void verifierUnicite(Vehicule vehicule) {
        vehicules.trouverParImmatriculation(vehicule.immatriculation())
                .filter(existant -> !existant.id().equals(vehicule.id()))
                .ifPresent(existant -> {
                    throw new ConflitException("IMMATRICULATION_DEJA_UTILISEE",
                            "Un véhicule immatriculé " + vehicule.immatriculation() + " existe déjà.");
                });
    }

    private static IntrouvableException introuvable(VehiculeId id) {
        return new IntrouvableException("VEHICULE_INTROUVABLE", "Aucun véhicule ne porte l'identifiant " + id + ".");
    }
}
