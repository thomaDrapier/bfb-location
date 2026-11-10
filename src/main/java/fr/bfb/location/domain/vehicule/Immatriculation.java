package fr.bfb.location.domain.vehicule;

import fr.bfb.location.domain.commun.DonneeInvalideException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Numéro d'immatriculation (objet-valeur), clé d'unicité métier d'un véhicule.
 *
 * <p>Le numéro est ramené à une forme canonique pour que « ab 123 cd », « AB123CD » et
 * « AB-123-CD » soient reconnus comme une seule et même plaque. Les plaques au format
 * français actuel (SIV) sont réécrites avec leurs tirets ; les autres formats (anciennes
 * plaques, plaques étrangères) sont acceptés tels quels, sans séparateurs.</p>
 */
public record Immatriculation(String valeur) {

    private static final Pattern SEPARATEURS = Pattern.compile("[\\s.\\-]");
    private static final Pattern FORMAT = Pattern.compile("[A-Z0-9]{2,12}");
    private static final Pattern FORMAT_SIV = Pattern.compile("([A-Z]{2})([0-9]{3})([A-Z]{2})");

    public Immatriculation {
        if (valeur == null || valeur.isBlank()) {
            throw new DonneeInvalideException("Le numéro d'immatriculation est obligatoire.");
        }
        String compact = SEPARATEURS.matcher(valeur).replaceAll("").toUpperCase(Locale.ROOT);
        if (!FORMAT.matcher(compact).matches()) {
            throw new DonneeInvalideException(
                    "Le numéro d'immatriculation doit comporter entre 2 et 12 lettres ou chiffres.");
        }
        // Plaque française actuelle (2 lettres, 3 chiffres, 2 lettres) : on remet les tirets.
        var siv = FORMAT_SIV.matcher(compact);
        valeur = siv.matches() ? siv.group(1) + "-" + siv.group(2) + "-" + siv.group(3) : compact;
    }

    @Override
    public String toString() {
        return valeur;
    }
}
