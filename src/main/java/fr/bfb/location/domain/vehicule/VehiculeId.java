package fr.bfb.location.domain.vehicule;

import fr.bfb.location.domain.commun.Texte;
import java.util.UUID;

/** Identifiant technique d'un véhicule (type dédié : impossible de le confondre avec un identifiant de client). */
public record VehiculeId(UUID valeur) {

    public VehiculeId {
        Texte.requis(valeur, "L'identifiant du véhicule");
    }

    public static VehiculeId generer() {
        return new VehiculeId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return valeur.toString();
    }
}
