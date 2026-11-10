package fr.bfb.location.infrastructure.web;

import fr.bfb.location.application.port.entree.ClientUseCases;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.infrastructure.web.dto.ClientRequest;
import fr.bfb.location.infrastructure.web.dto.ClientResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptateur d'entrée REST pour les clients.
 *
 * <p>Un contrôleur ne fait que trois choses : lire la requête HTTP, appeler le port d'entrée,
 * mettre le résultat en forme (JSON + code de statut). Il ne contient aucune règle métier et
 * ne connaît pas la base de données.</p>
 */
@RestController
@RequestMapping("/api/v1/clients")
@Tag(name = "Clients", description = "Gestion des clients (personnes physiques)")
public class ClientController {

    private final ClientUseCases clients;

    public ClientController(ClientUseCases clients) {
        this.clients = clients;
    }

    @PostMapping
    @Operation(summary = "Créer un client",
            description = "Refusé (409) si un client de mêmes nom, prénom et date de naissance existe déjà, "
                    + "ou si le numéro de permis appartient à un autre client.")
    public ResponseEntity<ClientResponse> creer(@Valid @RequestBody ClientRequest requete) {
        Client client = clients.creer(requete.versDonnees());
        // 201 Created + en-tête Location : l'adresse de la ressource qui vient d'être créée.
        return ResponseEntity.created(URI.create("/api/v1/clients/" + client.id()))
                .body(ClientResponse.depuis(client));
    }

    @GetMapping
    @Operation(summary = "Lister les clients")
    public List<ClientResponse> lister() {
        return clients.lister().stream().map(ClientResponse::depuis).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un client")
    public ClientResponse trouver(@PathVariable UUID id) {
        return ClientResponse.depuis(clients.trouver(new ClientId(id)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier un client", description = "Les règles d'unicité sont revérifiées.")
    public ClientResponse modifier(@PathVariable UUID id, @Valid @RequestBody ClientRequest requete) {
        return ClientResponse.depuis(clients.modifier(new ClientId(id), requete.versDonnees()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Supprimer un client", description = "Refusé (422) si le client possède des contrats.")
    public void supprimer(@PathVariable UUID id) {
        clients.supprimer(new ClientId(id));
    }
}
