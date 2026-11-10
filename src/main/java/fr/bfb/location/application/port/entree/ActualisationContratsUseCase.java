package fr.bfb.location.application.port.entree;

import fr.bfb.location.domain.contrat.Contrat;
import java.time.LocalDate;
import java.util.List;

/**
 * Port d'entrée : appliquer aux contrats les effets « du temps qui passe ».
 *
 * <p>Ce cas d'usage n'est pas déclenché par un utilisateur mais par le calendrier : un
 * planificateur l'appelle chaque nuit. Il peut aussi être appelé à la demande (API), et
 * l'appeler plusieurs fois le même jour ne change rien de plus (il est idempotent).</p>
 */
public interface ActualisationContratsUseCase {

    /**
     * Met les contrats à jour à la date du jour :
     * <ul>
     *   <li>les contrats en attente dont la date de début est arrivée démarrent ;</li>
     *   <li>… sauf si le véhicule n'est pas revenu (contrat précédent en retard) : ils sont annulés ;</li>
     *   <li>les contrats en cours dont la date de fin est dépassée passent en retard.</li>
     * </ul>
     */
    Rapport actualiser();

    /** Ce que l'actualisation a changé. */
    record Rapport(LocalDate date, List<Contrat> demarres, List<Contrat> passesEnRetard, List<Contrat> annules) {

        public boolean aChangeQuelqueChose() {
            return !demarres.isEmpty() || !passesEnRetard.isEmpty() || !annules.isEmpty();
        }
    }
}
