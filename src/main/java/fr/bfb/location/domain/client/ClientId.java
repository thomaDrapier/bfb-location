package fr.bfb.location.domain.client;

import fr.bfb.location.domain.commun.Texte;
import java.util.UUID;

/**
 * Identifiant technique d'un client.
 *
 * <p>Un type dédié plutôt qu'un simple {@code UUID} : le compilateur empêche ainsi de passer
 * par erreur l'identifiant d'un véhicule là où l'on attend celui d'un client.</p>
 */
public record ClientId(UUID valeur) {

    public ClientId {
        Texte.requis(valeur, "L'identifiant du client");
    }

    public static ClientId generer() {
        return new ClientId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return valeur.toString();
    }
}
