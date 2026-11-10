package fr.bfb.location.domain.commun;

/** La ressource demandée (client, véhicule, contrat) n'existe pas. */
public final class IntrouvableException extends DomaineException {

    public IntrouvableException(String code, String message) {
        super(code, message);
    }
}
