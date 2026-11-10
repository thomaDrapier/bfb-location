package fr.bfb.location.infrastructure.web;

import fr.bfb.location.application.port.entree.ActualisationContratsUseCase;
import fr.bfb.location.application.port.entree.ContratUseCases;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.ContratId;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.contrat.FiltreContrats;
import fr.bfb.location.domain.vehicule.VehiculeId;
import fr.bfb.location.infrastructure.web.dto.AnnulationRequest;
import fr.bfb.location.infrastructure.web.dto.ContratRequest;
import fr.bfb.location.infrastructure.web.dto.ContratResponse;
import fr.bfb.location.infrastructure.web.dto.RapportActualisationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptateur d'entrée REST pour les contrats de location.
 *
 * <p>Les changements d'état ne passent pas par un « PUT etat=… » mais par des actions nommées
 * ({@code /annulation}, {@code /restitution}) : l'API parle le langage du métier et il est
 * impossible de demander une transition qui n'existe pas.</p>
 */
@RestController
@RequestMapping("/api/v1/contrats")
@Tag(name = "Contrats", description = "Contrats de location : réservation, annulation, restitution, suivi dans le temps")
public class ContratController {

    private final ContratUseCases contrats;
    private final ActualisationContratsUseCase actualisation;

    public ContratController(ContratUseCases contrats, ActualisationContratsUseCase actualisation) {
        this.contrats = contrats;
        this.actualisation = actualisation;
    }

    @PostMapping
    @Operation(summary = "Créer un contrat de location",
            description = "Refusé si le véhicule est en panne (422) ou déjà réservé sur la période (409). "
                    + "Le contrat est créé EN_ATTENTE, ou directement EN_COURS s'il commence aujourd'hui.")
    public ResponseEntity<ContratResponse> creer(@Valid @RequestBody ContratRequest requete) {
        Contrat contrat = contrats.creer(requete.versDemande());
        return ResponseEntity.created(URI.create("/api/v1/contrats/" + contrat.id()))
                .body(ContratResponse.depuis(contrat));
    }

    @GetMapping
    @Operation(summary = "Rechercher des contrats",
            description = "Tous les filtres sont facultatifs et se cumulent : état, client, véhicule.")
    public List<ContratResponse> rechercher(@RequestParam(required = false) EtatContrat etat,
                                            @RequestParam(required = false) UUID clientId,
                                            @RequestParam(required = false) UUID vehiculeId) {
        FiltreContrats filtre = new FiltreContrats(
                etat,
                clientId == null ? null : new ClientId(clientId),
                vehiculeId == null ? null : new VehiculeId(vehiculeId));
        return ContratResponse.depuisListe(contrats.rechercher(filtre));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un contrat")
    public ContratResponse trouver(@PathVariable UUID id) {
        return ContratResponse.depuis(contrats.trouver(new ContratId(id)));
    }

    @PostMapping("/{id}/annulation")
    @Operation(summary = "Annuler un contrat", description = "Possible uniquement tant que le contrat est EN_ATTENTE.")
    public ContratResponse annuler(@PathVariable UUID id,
                                   @Valid @RequestBody(required = false) AnnulationRequest requete) {
        String motif = requete == null ? null : requete.motif();
        return ContratResponse.depuis(contrats.annuler(new ContratId(id), motif));
    }

    @PostMapping("/{id}/restitution")
    @Operation(summary = "Enregistrer la restitution du véhicule",
            description = "Le contrat (EN_COURS ou EN_RETARD) passe TERMINE et le véhicule redevient DISPONIBLE.")
    public ContratResponse restituer(@PathVariable UUID id) {
        return ContratResponse.depuis(contrats.restituer(new ContratId(id)));
    }

    @PostMapping("/actualisation")
    @Operation(summary = "Appliquer les effets du temps qui passe",
            description = "Démarre les contrats dont la date de début est arrivée, passe EN_RETARD ceux dont la "
                    + "date de fin est dépassée, et annule ceux qui ne peuvent pas démarrer parce que le véhicule "
                    + "n'a pas été rendu. Ce traitement tourne tout seul chaque nuit ; ce point d'entrée permet "
                    + "de le déclencher à la demande. Le relancer ne change rien de plus (idempotent).")
    public RapportActualisationResponse actualiser() {
        return RapportActualisationResponse.depuis(actualisation.actualiser());
    }
}
