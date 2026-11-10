package fr.bfb.location.infrastructure.web;

import fr.bfb.location.application.port.entree.VehiculeUseCases;
import fr.bfb.location.domain.contrat.Periode;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Vehicule;
import fr.bfb.location.domain.vehicule.VehiculeId;
import fr.bfb.location.infrastructure.web.dto.DeclarationPanneResponse;
import fr.bfb.location.infrastructure.web.dto.VehiculeRequest;
import fr.bfb.location.infrastructure.web.dto.VehiculeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Adaptateur d'entrée REST pour les véhicules du parc. */
@RestController
@RequestMapping("/api/v1/vehicules")
@Tag(name = "Véhicules", description = "Gestion du parc, des pannes et des disponibilités")
public class VehiculeController {

    private final VehiculeUseCases vehicules;

    public VehiculeController(VehiculeUseCases vehicules) {
        this.vehicules = vehicules;
    }

    @PostMapping
    @Operation(summary = "Ajouter un véhicule au parc",
            description = "Le véhicule est créé à l'état DISPONIBLE. Refusé (409) si l'immatriculation existe déjà.")
    public ResponseEntity<VehiculeResponse> creer(@Valid @RequestBody VehiculeRequest requete) {
        Vehicule vehicule = vehicules.creer(requete.versDonnees());
        return ResponseEntity.created(URI.create("/api/v1/vehicules/" + vehicule.id()))
                .body(VehiculeResponse.depuis(vehicule));
    }

    @GetMapping
    @Operation(summary = "Lister les véhicules", description = "Filtre facultatif sur l'état.")
    public List<VehiculeResponse> lister(@RequestParam(required = false) EtatVehicule etat) {
        return vehicules.lister(etat).stream().map(VehiculeResponse::depuis).toList();
    }

    @GetMapping("/disponibles")
    @Operation(summary = "Lister les véhicules louables sur une période",
            description = "Renvoie les véhicules qui ne sont pas en panne et n'ont aucun contrat actif "
                    + "sur la période demandée (bornes incluses).")
    public List<VehiculeResponse> listerLouables(@RequestParam LocalDate dateDebut, @RequestParam LocalDate dateFin) {
        return vehicules.listerLouables(new Periode(dateDebut, dateFin)).stream()
                .map(VehiculeResponse::depuis)
                .toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un véhicule")
    public VehiculeResponse trouver(@PathVariable UUID id) {
        return VehiculeResponse.depuis(vehicules.trouver(new VehiculeId(id)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier la fiche d'un véhicule",
            description = "L'état ne se modifie pas ici : utiliser les actions « panne » et « remise en service ».")
    public VehiculeResponse modifier(@PathVariable UUID id, @Valid @RequestBody VehiculeRequest requete) {
        return VehiculeResponse.depuis(vehicules.modifier(new VehiculeId(id), requete.versDonnees()));
    }

    @PostMapping("/{id}/panne")
    @Operation(summary = "Déclarer un véhicule en panne",
            description = "Le véhicule passe EN_PANNE. Ses contrats en attente sont annulés automatiquement ; "
                    + "s'il était en location, le contrat en cours est clôturé à la date du jour.")
    public DeclarationPanneResponse declarerEnPanne(@PathVariable UUID id) {
        return DeclarationPanneResponse.depuis(vehicules.declarerEnPanne(new VehiculeId(id)));
    }

    @PostMapping("/{id}/remise-en-service")
    @Operation(summary = "Remettre en service un véhicule réparé", description = "Le véhicule redevient DISPONIBLE.")
    public VehiculeResponse remettreEnService(@PathVariable UUID id) {
        return VehiculeResponse.depuis(vehicules.remettreEnService(new VehiculeId(id)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Retirer un véhicule du parc", description = "Refusé (422) si le véhicule possède des contrats.")
    public void supprimer(@PathVariable UUID id) {
        vehicules.supprimer(new VehiculeId(id));
    }
}
