package fr.bfb.location.application.service;

import fr.bfb.location.application.port.entree.ActualisationContratsUseCase;
import fr.bfb.location.application.port.sortie.ContratRepository;
import fr.bfb.location.application.port.sortie.Horloge;
import fr.bfb.location.application.port.sortie.VehiculeRepository;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.vehicule.Vehicule;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Cas d'usage « le temps qui passe » : démarre, met en retard ou annule les contrats selon la date du jour.
 *
 * <p>Le traitement est <strong>idempotent</strong> : il ne regarde que la date du jour et l'état
 * actuel des contrats. On peut le relancer autant de fois que l'on veut (après une panne du
 * serveur, par exemple) : il rattrape ce qui devait être fait et ne refait rien d'autre.</p>
 */
public class ActualisationContratsService implements ActualisationContratsUseCase {

    static final String MOTIF_VEHICULE_NON_RESTITUE =
            "Véhicule non restitué à temps : le contrat précédent est en retard";
    static final String MOTIF_VEHICULE_EN_PANNE = "Véhicule en panne à la date de début de la location";
    static final String MOTIF_VEHICULE_INTROUVABLE = "Véhicule introuvable à la date de début de la location";

    private final ContratRepository contrats;
    private final VehiculeRepository vehicules;
    private final Horloge horloge;

    public ActualisationContratsService(ContratRepository contrats, VehiculeRepository vehicules, Horloge horloge) {
        this.contrats = contrats;
        this.vehicules = vehicules;
        this.horloge = horloge;
    }

    @Override
    public Rapport actualiser() {
        LocalDate aujourdhui = horloge.aujourdhui();
        List<Contrat> demarres = new ArrayList<>();
        List<Contrat> annules = new ArrayList<>();
        List<Contrat> passesEnRetard = new ArrayList<>();

        // Étape 1 : les contrats en attente dont la date de début est arrivée (du plus ancien au plus récent).
        for (Contrat contrat : contrats.listerParEtat(EtatContrat.EN_ATTENTE)) {
            if (contrat.doitDemarrerAu(aujourdhui)) {
                demarrerOuAnnuler(contrat, demarres, annules);
            }
        }

        // Étape 2 : les contrats en cours dont la date de fin est dépassée.
        // Règle du sujet : « si un client ne ramène pas le véhicule avant la date de fin du contrat,
        // le contrat doit passer au statut en retard ».
        for (Contrat contrat : contrats.listerParEtat(EtatContrat.EN_COURS)) {
            if (contrat.estEnRetardAu(aujourdhui)) {
                contrat.marquerEnRetard();
                passesEnRetard.add(contrats.enregistrer(contrat));
            }
        }

        return new Rapport(aujourdhui, demarres, passesEnRetard, annules);
    }

    /**
     * Le jour du départ est arrivé : le contrat démarre si le véhicule est bien au parc.
     *
     * <p>Règle du sujet : « si [un] retard s'éternise et empêche le démarrage du contrat suivant,
     * celui-ci doit passer au statut annulé ». Concrètement : le véhicule est encore chez le
     * client précédent (état « en location »), donc on ne peut pas le remettre au suivant.</p>
     */
    private void demarrerOuAnnuler(Contrat contrat, List<Contrat> demarres, List<Contrat> annules) {
        Optional<Vehicule> vehiculeTrouve = vehicules.trouverParIdAvecVerrou(contrat.vehiculeId());
        if (vehiculeTrouve.isPresent() && vehiculeTrouve.get().estDisponible()) {
            Vehicule vehicule = vehiculeTrouve.get();
            contrat.demarrer();
            vehicule.partirEnLocation();
            vehicules.enregistrer(vehicule);
            demarres.add(contrats.enregistrer(contrat));
            return;
        }
        String motif = vehiculeTrouve
                .map(vehicule -> vehicule.estEnPanne() ? MOTIF_VEHICULE_EN_PANNE : MOTIF_VEHICULE_NON_RESTITUE)
                .orElse(MOTIF_VEHICULE_INTROUVABLE);
        contrat.annuler(motif);
        annules.add(contrats.enregistrer(contrat));
    }
}
