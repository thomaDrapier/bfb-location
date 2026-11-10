package fr.bfb.location.domain.client;

import fr.bfb.location.domain.commun.DonneeInvalideException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Numéro de permis de conduire (objet-valeur).
 *
 * <p>Le numéro est ramené à une forme canonique (majuscules, sans espaces, points ni tirets) :
 * « 12 ab 34567 » et « 12AB34567 » désignent le même permis. C'est indispensable pour que la
 * règle « deux clients ne peuvent pas avoir le même numéro de permis » ne soit pas contournée
 * par une simple différence de saisie.</p>
 *
 * <p>Le format accepté est volontairement large (5 à 20 lettres ou chiffres) car les formats
 * de permis ont changé au fil du temps et diffèrent d'un pays à l'autre.</p>
 */
public record NumeroPermis(String valeur) {

    private static final Pattern SEPARATEURS = Pattern.compile("[\\s.\\-]");
    private static final Pattern FORMAT = Pattern.compile("[A-Z0-9]{5,20}");

    public NumeroPermis {
        if (valeur == null || valeur.isBlank()) {
            throw new DonneeInvalideException("Le numéro de permis est obligatoire.");
        }
        valeur = SEPARATEURS.matcher(valeur).replaceAll("").toUpperCase(Locale.ROOT);
        if (!FORMAT.matcher(valeur).matches()) {
            throw new DonneeInvalideException(
                    "Le numéro de permis doit comporter entre 5 et 20 lettres ou chiffres.");
        }
    }

    @Override
    public String toString() {
        return valeur;
    }
}
