package fr.bfb.location.infrastructure.web.dto;

import fr.bfb.location.application.port.entree.DonneesVehicule;
import fr.bfb.location.domain.vehicule.Motorisation;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Corps JSON attendu pour créer ou modifier un véhicule.
 * L'état n'y figure pas : il ne change que par les actions « panne » et « remise en service », et par les contrats.
 */
public record VehiculeRequest(
        @Schema(example = "Renault")
        @NotBlank(message = "La marque est obligatoire.")
        @Size(max = 100, message = "La marque ne doit pas dépasser 100 caractères.")
        String marque,

        @Schema(example = "Clio")
        @NotBlank(message = "Le modèle est obligatoire.")
        @Size(max = 100, message = "Le modèle ne doit pas dépasser 100 caractères.")
        String modele,

        @Schema(example = "ESSENCE")
        @NotNull(message = "La motorisation est obligatoire.")
        Motorisation motorisation,

        @Schema(example = "Bleu")
        @NotBlank(message = "La couleur est obligatoire.")
        @Size(max = 50, message = "La couleur ne doit pas dépasser 50 caractères.")
        String couleur,

        @Schema(example = "AB-123-CD")
        @NotBlank(message = "Le numéro d'immatriculation est obligatoire.")
        String immatriculation,

        @Schema(example = "2023-06-15")
        @NotNull(message = "La date d'acquisition est obligatoire.")
        LocalDate dateAcquisition) {

    /** Traduit le JSON reçu en données d'entrée du cas d'usage. */
    public DonneesVehicule versDonnees() {
        return new DonneesVehicule(marque, modele, motorisation, couleur, immatriculation, dateAcquisition);
    }
}
