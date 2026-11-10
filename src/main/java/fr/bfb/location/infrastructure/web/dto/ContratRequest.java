package fr.bfb.location.infrastructure.web.dto;

import fr.bfb.location.application.port.entree.DemandeDeLocation;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.vehicule.VehiculeId;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

/** Corps JSON attendu pour créer un contrat de location. */
public record ContratRequest(
        @NotNull(message = "L'identifiant du client est obligatoire.")
        UUID clientId,

        @NotNull(message = "L'identifiant du véhicule est obligatoire.")
        UUID vehiculeId,

        @Schema(example = "2026-12-01", description = "Premier jour de location (inclus).")
        @NotNull(message = "La date de début est obligatoire.")
        LocalDate dateDebut,

        @Schema(example = "2026-12-05", description = "Dernier jour de location (inclus) : le véhicule doit être rendu ce jour-là au plus tard.")
        @NotNull(message = "La date de fin est obligatoire.")
        LocalDate dateFin) {

    /** Traduit le JSON reçu en demande pour le cas d'usage. */
    public DemandeDeLocation versDemande() {
        return new DemandeDeLocation(new ClientId(clientId), new VehiculeId(vehiculeId), dateDebut, dateFin);
    }
}
