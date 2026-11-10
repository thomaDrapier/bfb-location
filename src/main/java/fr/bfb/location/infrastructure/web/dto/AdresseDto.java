package fr.bfb.location.infrastructure.web.dto;

import fr.bfb.location.domain.client.Adresse;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Adresse postale, en entrée comme en sortie de l'API. */
public record AdresseDto(
        @Schema(example = "12 rue de la Paix")
        @NotBlank(message = "La rue est obligatoire.")
        @Size(max = 255, message = "La rue ne doit pas dépasser 255 caractères.")
        String rue,

        @Schema(example = "75002")
        @NotBlank(message = "Le code postal est obligatoire.")
        @Size(max = 10, message = "Le code postal ne doit pas dépasser 10 caractères.")
        String codePostal,

        @Schema(example = "Paris")
        @NotBlank(message = "La ville est obligatoire.")
        @Size(max = 100, message = "La ville ne doit pas dépasser 100 caractères.")
        String ville,

        @Schema(example = "France", description = "Facultatif : « France » par défaut.")
        @Size(max = 100, message = "Le pays ne doit pas dépasser 100 caractères.")
        String pays) {

    public static AdresseDto depuis(Adresse adresse) {
        return new AdresseDto(adresse.rue(), adresse.codePostal(), adresse.ville(), adresse.pays());
    }
}
