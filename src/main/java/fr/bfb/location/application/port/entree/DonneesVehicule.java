package fr.bfb.location.application.port.entree;

import fr.bfb.location.domain.vehicule.Motorisation;
import java.time.LocalDate;

/**
 * Informations saisies pour créer ou modifier un véhicule.
 * L'état n'en fait pas partie : il ne change que par les actions métier (panne, location…).
 */
public record DonneesVehicule(
        String marque,
        String modele,
        Motorisation motorisation,
        String couleur,
        String immatriculation,
        LocalDate dateAcquisition) {
}
