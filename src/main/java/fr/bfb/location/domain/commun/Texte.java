package fr.bfb.location.domain.commun;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Petites fonctions de nettoyage et de contrôle des textes saisis, partagées par tout le domaine. */
public final class Texte {

    private static final Pattern ESPACES = Pattern.compile("\\s+");
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Pattern NI_LETTRE_NI_CHIFFRE = Pattern.compile("[^\\p{L}\\p{N}]+");

    private Texte() {
    }

    /**
     * Contrôle un texte obligatoire et le renvoie « propre » :
     * sans espaces autour, et sans espaces multiples à l'intérieur.
     *
     * @param champ nom du champ tel qu'il apparaîtra dans le message d'erreur (ex. « Le nom »)
     */
    public static String obligatoire(String valeur, String champ, int longueurMax) {
        if (valeur == null || valeur.isBlank()) {
            throw new DonneeInvalideException(champ + " est obligatoire.");
        }
        String propre = ESPACES.matcher(valeur.strip()).replaceAll(" ");
        if (propre.length() > longueurMax) {
            throw new DonneeInvalideException(champ + " ne doit pas dépasser " + longueurMax + " caractères.");
        }
        return propre;
    }

    /**
     * Transforme un texte en clé de comparaison : minuscules, sans accents, sans ponctuation.
     *
     * <p>Sert à détecter les doublons malgré les différences de saisie :
     * « Hélène DUPONT-MARTIN » et « helene dupont martin » donnent la même clé.</p>
     */
    public static String cleDeComparaison(String valeur) {
        String sansAccents = ACCENTS.matcher(Normalizer.normalize(valeur, Normalizer.Form.NFD)).replaceAll("");
        return NI_LETTRE_NI_CHIFFRE.matcher(sansAccents).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
    }

    /** Contrôle qu'une valeur obligatoire (date, identifiant, objet-valeur…) est bien renseignée. */
    public static <T> T requis(T valeur, String champ) {
        if (valeur == null) {
            throw new DonneeInvalideException(champ + " est obligatoire.");
        }
        return valeur;
    }
}
