package fr.bfb.location.domain.contrat;

import fr.bfb.location.domain.commun.DonneeInvalideException;
import fr.bfb.location.domain.commun.Texte;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Période de location, du jour de début au jour de fin <strong>inclus</strong> (objet-valeur).
 *
 * <p>Le sujet parle de « date » de début et de fin : on raisonne donc à la journée. Les deux
 * bornes sont incluses, ce qui signifie qu'un véhicule rendu le 10 ne peut repartir que le 11
 * (la journée du retour sert de marge pour le contrôle et le nettoyage).</p>
 */
public record Periode(LocalDate debut, LocalDate fin) {

    public Periode {
        Texte.requis(debut, "La date de début");
        Texte.requis(fin, "La date de fin");
        if (fin.isBefore(debut)) {
            throw new DonneeInvalideException("PERIODE_INVALIDE",
                    "La date de fin (" + fin + ") ne peut pas précéder la date de début (" + debut + ").");
        }
    }

    /**
     * Deux périodes se chevauchent si elles ont au moins un jour en commun.
     * C'est le cœur de la règle « un véhicule ne peut être loué que par un seul client sur une période donnée ».
     */
    public boolean chevauche(Periode autre) {
        return !debut.isAfter(autre.fin) && !autre.debut.isAfter(fin);
    }

    public boolean contient(LocalDate jour) {
        return !jour.isBefore(debut) && !jour.isAfter(fin);
    }

    /** Durée en jours, bornes incluses : du 1er au 3 = 3 jours. */
    public long nombreDeJours() {
        return ChronoUnit.DAYS.between(debut, fin) + 1;
    }

    @Override
    public String toString() {
        return "du " + debut + " au " + fin;
    }
}
