package fr.bfb.location.infrastructure.planification;

import fr.bfb.location.application.port.entree.ActualisationContratsUseCase;
import fr.bfb.location.application.port.entree.ActualisationContratsUseCase.Rapport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Adaptateur d'entrée : c'est le calendrier (et non un utilisateur) qui déclenche ici un cas d'usage.
 *
 * <p>Deux déclencheurs :</p>
 * <ul>
 *   <li>chaque nuit, peu après minuit (heure de Paris), puisque les contrats se gèrent à la journée ;</li>
 *   <li>à chaque démarrage de l'application, pour rattraper les nuits où elle était arrêtée.</li>
 * </ul>
 *
 * <p>Le planificateur ne contient aucune règle : il se contente d'appeler le port d'entrée,
 * exactement comme le ferait un contrôleur REST.</p>
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "bfb.actualisation.planifiee", havingValue = "true", matchIfMissing = true)
public class PlanificateurActualisation {

    private static final Logger journal = LoggerFactory.getLogger(PlanificateurActualisation.class);

    private final ActualisationContratsUseCase actualisation;

    public PlanificateurActualisation(ActualisationContratsUseCase actualisation) {
        this.actualisation = actualisation;
    }

    @Scheduled(cron = "${bfb.actualisation.cron}", zone = "${bfb.fuseau-horaire}")
    public void chaqueNuit() {
        actualiser("planification nocturne");
    }

    @EventListener(ApplicationReadyEvent.class)
    public void auDemarrage() {
        actualiser("démarrage de l'application");
    }

    private void actualiser(String declencheur) {
        try {
            Rapport rapport = actualisation.actualiser();
            journal.info("Actualisation des contrats ({}) au {} : {} démarré(s), {} en retard, {} annulé(s).",
                    declencheur, rapport.date(), rapport.demarres().size(),
                    rapport.passesEnRetard().size(), rapport.annules().size());
        } catch (RuntimeException erreur) {
            // On ne laisse pas l'erreur arrêter le planificateur : le traitement est idempotent,
            // il rattrapera tout au prochain passage (ou via POST /api/v1/contrats/actualisation).
            journal.error("Échec de l'actualisation des contrats ({}).", declencheur, erreur);
        }
    }
}
