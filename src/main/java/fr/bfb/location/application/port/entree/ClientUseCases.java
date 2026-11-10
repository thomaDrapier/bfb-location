package fr.bfb.location.application.port.entree;

import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.client.ClientId;
import java.util.List;

/**
 * Port d'entrée : tout ce que le monde extérieur peut demander à propos des clients.
 *
 * <p>L'API REST (et demain une interface graphique, un import de fichier, un bus de messages…)
 * ne connaît que cette interface : elle ignore comment le cas d'usage est réalisé.</p>
 */
public interface ClientUseCases {

    /** Crée un client. Refusé si un client de même identité ou de même permis existe déjà. */
    Client creer(DonneesClient donnees);

    /** Modifie un client, en revérifiant les règles d'unicité. */
    Client modifier(ClientId id, DonneesClient donnees);

    Client trouver(ClientId id);

    List<Client> lister();

    /** Supprime un client. Refusé s'il possède des contrats (on ne casse pas l'historique). */
    void supprimer(ClientId id);
}
