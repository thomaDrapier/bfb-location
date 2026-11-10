package fr.bfb.location.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** Corps JSON (facultatif) d'une demande d'annulation de contrat. */
public record AnnulationRequest(
        @Schema(example = "Le client a changé ses dates de vacances")
        @Size(max = 255, message = "Le motif ne doit pas dépasser 255 caractères.")
        String motif) {
}
