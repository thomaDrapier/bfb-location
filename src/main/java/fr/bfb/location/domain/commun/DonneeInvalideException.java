package fr.bfb.location.domain.commun;

/** Une donnée fournie ne respecte pas un invariant du modèle (champ vide, date incohérente…). */
public final class DonneeInvalideException extends DomaineException {

    public DonneeInvalideException(String message) {
        this("DONNEE_INVALIDE", message);
    }

    public DonneeInvalideException(String code, String message) {
        super(code, message);
    }
}
