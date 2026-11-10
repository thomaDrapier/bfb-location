package fr.bfb.location.infrastructure.demo;

import fr.bfb.location.application.port.entree.ActualisationContratsUseCase;
import fr.bfb.location.infrastructure.horloge.HorlogeReglable;
import fr.bfb.location.infrastructure.web.dto.RapportActualisationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Outil de démonstration : régler la date du jour pour simuler « le temps qui passe ».
 *
 * <p>Ce contrôleur n'existe que si l'horloge réglable est activée
 * ({@code bfb.horloge.reglable=true}, profil {@code demo}). En configuration normale, ces
 * adresses n'existent pas : personne ne peut changer la date d'une application en production.</p>
 */
@RestController
@RequestMapping("/api/v1/demo/horloge")
@ConditionalOnProperty(name = "bfb.horloge.reglable", havingValue = "true")
@Tag(name = "Démonstration", description = "Voyage dans le temps (disponible uniquement avec le profil « demo »)")
public class HorlogeDemoController {

    private final HorlogeReglable horloge;
    private final ActualisationContratsUseCase actualisation;

    public HorlogeDemoController(HorlogeReglable horloge, ActualisationContratsUseCase actualisation) {
        this.horloge = horloge;
        this.actualisation = actualisation;
    }

    @GetMapping
    @Operation(summary = "Consulter la date du jour vue par l'application")
    public EtatHorloge consulter() {
        return new EtatHorloge(horloge.aujourdhui(), horloge.dateImposee().isPresent());
    }

    @PutMapping
    @Operation(summary = "Régler la date du jour",
            description = "Fige la date puis applique aussitôt les effets du temps qui passe "
                    + "(démarrages, retards, annulations). La réponse indique ce qui a changé.")
    public RapportActualisationResponse regler(@Valid @RequestBody ReglageHorloge reglage) {
        horloge.reglerSur(reglage.date());
        return RapportActualisationResponse.depuis(actualisation.actualiser());
    }

    @DeleteMapping
    @Operation(summary = "Revenir à la vraie date du jour")
    public EtatHorloge reinitialiser() {
        horloge.reinitialiser();
        return consulter();
    }

    /** Corps JSON attendu pour régler l'horloge. */
    public record ReglageHorloge(
            @Schema(example = "2026-12-20")
            @NotNull(message = "La date est obligatoire.")
            LocalDate date) {
    }

    /** La date vue par l'application, et si elle a été imposée ou non. */
    public record EtatHorloge(LocalDate date, boolean imposee) {
    }
}
