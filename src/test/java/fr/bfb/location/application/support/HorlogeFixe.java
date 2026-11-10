package fr.bfb.location.application.support;

import fr.bfb.location.application.port.sortie.Horloge;
import java.time.LocalDate;

/** Horloge de test : elle donne la date qu'on lui a fixée, et on peut l'avancer à volonté. */
public class HorlogeFixe implements Horloge {

    private LocalDate date;

    public HorlogeFixe(LocalDate date) {
        this.date = date;
    }

    @Override
    public LocalDate aujourdhui() {
        return date;
    }

    public void avancerDe(int jours) {
        date = date.plusDays(jours);
    }
}
