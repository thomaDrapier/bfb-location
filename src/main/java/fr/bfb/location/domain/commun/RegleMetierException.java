package fr.bfb.location.domain.commun;

/**
 * La demande est bien formée mais une règle métier l'interdit dans l'état actuel :
 * louer un véhicule en panne, annuler un contrat déjà démarré, etc.
 */
public final class RegleMetierException extends DomaineException {

    public RegleMetierException(String code, String message) {
        super(code, message);
    }
}
