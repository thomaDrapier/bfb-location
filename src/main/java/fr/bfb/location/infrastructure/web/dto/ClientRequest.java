package fr.bfb.location.infrastructure.web.dto;

import fr.bfb.location.application.port.entree.DonneesClient;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Corps JSON attendu pour créer ou modifier un client.
 *
 * <p>Les annotations de validation servent au confort de l'appelant : en cas de saisie
 * incomplète, il reçoit d'un coup la liste de <em>tous</em> les champs en erreur. Les règles
 * métier, elles, restent garanties par le domaine, que l'on passe par l'API ou non.</p>
 */
public record ClientRequest(
        @Schema(example = "Dupont")
        @NotBlank(message = "Le nom est obligatoire.")
        @Size(max = 100, message = "Le nom ne doit pas dépasser 100 caractères.")
        String nom,

        @Schema(example = "Marie")
        @NotBlank(message = "Le prénom est obligatoire.")
        @Size(max = 100, message = "Le prénom ne doit pas dépasser 100 caractères.")
        String prenom,

        @Schema(example = "1990-04-12")
        @NotNull(message = "La date de naissance est obligatoire.")
        LocalDate dateNaissance,

        @Schema(example = "12AB34567")
        @NotBlank(message = "Le numéro de permis est obligatoire.")
        String numeroPermis,

        @NotNull(message = "L'adresse est obligatoire.")
        @Valid
        AdresseDto adresse) {

    /** Traduit le JSON reçu en données d'entrée du cas d'usage. */
    public DonneesClient versDonnees() {
        return new DonneesClient(nom, prenom, dateNaissance, numeroPermis,
                adresse.rue(), adresse.codePostal(), adresse.ville(), adresse.pays());
    }
}
