package fr.bfb.location.infrastructure.horloge;

import fr.bfb.location.application.port.sortie.Horloge;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Adaptateur de sortie : une horloge que l'on peut régler, pour la démonstration et les tests.
 *
 * <p>Elle permet de « voyager dans le temps » : on avance la date de quelques jours et l'on
 * observe les retards et les annulations, sans attendre réellement. Elle n'est activée que si
 * la propriété {@code bfb.horloge.reglable=true} est présente (profil {@code demo}) ;
 * en production, c'est {@link HorlogeSysteme} qui est utilisée.</p>
 *
 * <p>C'est l'illustration la plus simple de l'intérêt des ports : le métier ne sait pas
 * laquelle des deux horloges il utilise.</p>
 */
@Component
@ConditionalOnProperty(name = "bfb.horloge.reglable", havingValue = "true")
public class HorlogeReglable implements Horloge {

    private final ZoneId fuseau;

    /** Date imposée, ou {@code null} pour suivre la vraie date. {@code volatile} : lue et écrite par plusieurs fils d'exécution. */
    private volatile LocalDate dateImposee;

    public HorlogeReglable(@Value("${bfb.fuseau-horaire}") ZoneId fuseau) {
        this.fuseau = fuseau;
    }

    @Override
    public LocalDate aujourdhui() {
        LocalDate imposee = dateImposee;
        return imposee != null ? imposee : LocalDate.now(fuseau);
    }

    /** Fige l'horloge sur la date indiquée. */
    public void reglerSur(LocalDate date) {
        this.dateImposee = date;
    }

    /** Revient à la vraie date du jour. */
    public void reinitialiser() {
        this.dateImposee = null;
    }

    /** La date imposée, s'il y en a une. */
    public Optional<LocalDate> dateImposee() {
        return Optional.ofNullable(dateImposee);
    }
}
