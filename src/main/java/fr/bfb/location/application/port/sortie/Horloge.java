package fr.bfb.location.application.port.sortie;

import java.time.LocalDate;

/**
 * Port de sortie : « quel jour sommes-nous ? ».
 *
 * <p>Le sujet demande de gérer « le temps qui passe » (retards, démarrages). Si le code métier
 * appelait directement {@code LocalDate.now()}, il serait impossible de tester un retard sans
 * attendre réellement plusieurs jours. En passant par ce port, les tests et la démonstration
 * peuvent fournir la date de leur choix.</p>
 */
public interface Horloge {

    /** La date du jour, dans le fuseau horaire de l'entreprise. */
    LocalDate aujourdhui();
}
