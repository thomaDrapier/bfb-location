package fr.bfb.location.domain.commun;

/**
 * La demande entre en conflit avec une donnée déjà présente :
 * doublon (client, permis, immatriculation) ou véhicule déjà loué sur la période.
 */
public final class ConflitException extends DomaineException {

    public ConflitException(String code, String message) {
        super(code, message);
    }
}
