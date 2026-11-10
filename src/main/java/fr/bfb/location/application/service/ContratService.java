package fr.bfb.location.application.service;

import fr.bfb.location.application.port.entree.ContratUseCases;
import fr.bfb.location.application.port.entree.DemandeDeLocation;
import fr.bfb.location.application.port.sortie.ClientRepository;
import fr.bfb.location.application.port.sortie.ContratRepository;
import fr.bfb.location.application.port.sortie.Horloge;
import fr.bfb.location.application.port.sortie.VehiculeRepository;
import fr.bfb.location.domain.commun.IntrouvableException;
import fr.bfb.location.domain.commun.Texte;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.ContratId;
import fr.bfb.location.domain.contrat.DisponibiliteVehicule;
import fr.bfb.location.domain.contrat.FiltreContrats;
import fr.bfb.location.domain.contrat.Periode;
import fr.bfb.location.domain.vehicule.Vehicule;
import java.time.LocalDate;
import java.util.List;

/** Cas d'usage des contrats : réserver, annuler, restituer. */
public class ContratService implements ContratUseCases {

    static final String MOTIF_ANNULATION_PAR_DEFAUT = "Annulation à la demande du client";

    private final ContratRepository contrats;
    private final ClientRepository clients;
    private final VehiculeRepository vehicules;
    private final Horloge horloge;

    public ContratService(ContratRepository contrats, ClientRepository clients,
                          VehiculeRepository vehicules, Horloge horloge) {
        this.contrats = contrats;
        this.clients = clients;
        this.vehicules = vehicules;
        this.horloge = horloge;
    }

    @Override
    public Contrat creer(DemandeDeLocation demande) {
        Texte.requis(demande.clientId(), "Le client");
        Texte.requis(demande.vehiculeId(), "Le véhicule");
        LocalDate aujourdhui = horloge.aujourdhui();

        // 1. Le client doit exister.
        if (clients.trouverParId(demande.clientId()).isEmpty()) {
            throw new IntrouvableException("CLIENT_INTROUVABLE",
                    "Aucun client ne porte l'identifiant " + demande.clientId() + ".");
        }

        // 2. On charge le véhicule EN LE VERROUILLANT : deux réservations simultanées du même
        //    véhicule passent l'une après l'autre, jamais en même temps (pas de double réservation).
        Vehicule vehicule = vehicules.trouverParIdAvecVerrou(demande.vehiculeId()).orElseThrow(() ->
                new IntrouvableException("VEHICULE_INTROUVABLE",
                        "Aucun véhicule ne porte l'identifiant " + demande.vehiculeId() + "."));

        // 3. Le domaine valide les dates, puis les règles « pas en panne » et « pas déjà loué ».
        Periode periode = new Periode(demande.dateDebut(), demande.dateFin());
        Contrat contrat = Contrat.creer(demande.clientId(), vehicule.id(), periode, aujourdhui);
        DisponibiliteVehicule.verifier(vehicule, periode, contrats.listerActifsDuVehicule(vehicule.id()), aujourdhui);

        // 4. Une location qui commence aujourd'hui démarre tout de suite : le véhicule part avec le client.
        if (contrat.doitDemarrerAu(aujourdhui)) {
            contrat.demarrer();
            vehicule.partirEnLocation();
            vehicules.enregistrer(vehicule);
        }
        return contrats.enregistrer(contrat);
    }

    @Override
    public Contrat trouver(ContratId id) {
        return contrats.trouverParId(id).orElseThrow(() ->
                new IntrouvableException("CONTRAT_INTROUVABLE", "Aucun contrat ne porte l'identifiant " + id + "."));
    }

    @Override
    public List<Contrat> rechercher(FiltreContrats filtre) {
        return contrats.rechercher(filtre);
    }

    @Override
    public Contrat annuler(ContratId id, String motif) {
        Contrat contrat = trouver(id);
        contrat.annuler(motif == null || motif.isBlank() ? MOTIF_ANNULATION_PAR_DEFAUT : motif);
        return contrats.enregistrer(contrat);
    }

    /**
     * Le client rend le véhicule. Le contrat (en cours ou en retard) est terminé et le véhicule
     * redevient disponible, dans la même transaction.
     */
    @Override
    public Contrat restituer(ContratId id) {
        Contrat contrat = trouver(id);
        Vehicule vehicule = vehicules.trouverParIdAvecVerrou(contrat.vehiculeId()).orElseThrow(() ->
                new IntrouvableException("VEHICULE_INTROUVABLE",
                        "Le véhicule du contrat " + id + " est introuvable."));
        // Les deux objets vérifient eux-mêmes que l'opération a un sens :
        // le contrat doit être en cours ou en retard, le véhicule doit être en location.
        contrat.terminer(horloge.aujourdhui(), null);
        vehicule.revenirDeLocation();
        vehicules.enregistrer(vehicule);
        return contrats.enregistrer(contrat);
    }
}
