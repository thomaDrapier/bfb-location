package fr.bfb.location.domain.commun;

/**
 * Racine de toutes les erreurs métier.
 *
 * <p>Le domaine ne connaît pas HTTP : il signale seulement <em>quel type</em> de problème
 * il a rencontré (donnée invalide, ressource introuvable, conflit, règle violée).
 * C'est l'adaptateur web qui traduira chaque type en code de statut HTTP.</p>
 *
 * <p>Le {@code code} est un identifiant stable (ex. {@code VEHICULE_EN_PANNE}) destiné aux
 * programmes appelants ; le message, lui, est destiné aux humains.</p>
 */
public abstract sealed class DomaineException extends RuntimeException
        permits DonneeInvalideException, IntrouvableException, ConflitException, RegleMetierException {

    private final String code;

    protected DomaineException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
