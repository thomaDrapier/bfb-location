package fr.bfb.location.infrastructure.horloge;

import fr.bfb.location.application.port.sortie.Horloge;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Adaptateur de sortie : l'horloge « normale », qui donne la vraie date du jour.
 *
 * <p>La date est calculée dans le fuseau horaire de l'entreprise et non dans celui du serveur :
 * un serveur réglé sur l'heure universelle (cas courant dans le cloud) croirait sinon, entre
 * minuit et 2 h du matin à Paris, que l'on est encore la veille.</p>
 */
@Component
@ConditionalOnProperty(name = "bfb.horloge.reglable", havingValue = "false", matchIfMissing = true)
public class HorlogeSysteme implements Horloge {

    private final ZoneId fuseau;

    public HorlogeSysteme(@Value("${bfb.fuseau-horaire}") ZoneId fuseau) {
        this.fuseau = fuseau;
    }

    @Override
    public LocalDate aujourdhui() {
        return LocalDate.now(fuseau);
    }
}
