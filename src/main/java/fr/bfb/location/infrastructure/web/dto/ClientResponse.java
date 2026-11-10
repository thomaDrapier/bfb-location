package fr.bfb.location.infrastructure.web.dto;

import fr.bfb.location.domain.client.Client;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Représentation JSON d'un client renvoyée par l'API.
 *
 * <p>On n'expose jamais directement l'objet du domaine : le format de l'API est un contrat
 * passé avec les appelants, il doit pouvoir rester stable même si le modèle interne évolue.</p>
 */
public record ClientResponse(
        UUID id,
        String nom,
        String prenom,
        LocalDate dateNaissance,
        String numeroPermis,
        AdresseDto adresse) {

    public static ClientResponse depuis(Client client) {
        return new ClientResponse(client.id().valeur(), client.nom(), client.prenom(), client.dateNaissance(),
                client.numeroPermis().valeur(), AdresseDto.depuis(client.adresse()));
    }
}
