package fr.bfb.location.infrastructure.web.dto;

import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Motorisation;
import fr.bfb.location.domain.vehicule.Vehicule;
import java.time.LocalDate;
import java.util.UUID;

/** Représentation JSON d'un véhicule renvoyée par l'API. */
public record VehiculeResponse(
        UUID id,
        String marque,
        String modele,
        Motorisation motorisation,
        String couleur,
        String immatriculation,
        LocalDate dateAcquisition,
        EtatVehicule etat) {

    public static VehiculeResponse depuis(Vehicule vehicule) {
        return new VehiculeResponse(vehicule.id().valeur(), vehicule.marque(), vehicule.modele(),
                vehicule.motorisation(), vehicule.couleur(), vehicule.immatriculation().valeur(),
                vehicule.dateAcquisition(), vehicule.etat());
    }
}
