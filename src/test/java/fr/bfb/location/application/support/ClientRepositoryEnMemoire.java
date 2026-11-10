package fr.bfb.location.application.support;

import fr.bfb.location.application.port.sortie.ClientRepository;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.client.NumeroPermis;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Faux référentiel de clients, en mémoire, pour tester les cas d'usage sans base de données.
 *
 * <p>C'est un adaptateur comme un autre : il implémente le même port que l'adaptateur JPA.
 * Il range et rend des <em>copies</em>, comme le ferait une vraie base : un test qui oublierait
 * d'appeler {@code enregistrer} ne verrait pas ses modifications conservées.</p>
 */
public class ClientRepositoryEnMemoire implements ClientRepository {

    private final Map<ClientId, Client> clients = new LinkedHashMap<>();

    @Override
    public Client enregistrer(Client client) {
        clients.put(client.id(), copie(client));
        return client;
    }

    @Override
    public Optional<Client> trouverParId(ClientId id) {
        return Optional.ofNullable(clients.get(id)).map(ClientRepositoryEnMemoire::copie);
    }

    @Override
    public Optional<Client> trouverParIdentite(String nomNormalise, String prenomNormalise, LocalDate dateNaissance) {
        return clients.values().stream()
                .filter(c -> c.nomNormalise().equals(nomNormalise)
                        && c.prenomNormalise().equals(prenomNormalise)
                        && c.dateNaissance().equals(dateNaissance))
                .findFirst()
                .map(ClientRepositoryEnMemoire::copie);
    }

    @Override
    public Optional<Client> trouverParNumeroPermis(NumeroPermis numeroPermis) {
        return clients.values().stream()
                .filter(c -> c.numeroPermis().equals(numeroPermis))
                .findFirst()
                .map(ClientRepositoryEnMemoire::copie);
    }

    @Override
    public List<Client> listerTous() {
        return clients.values().stream().map(ClientRepositoryEnMemoire::copie).toList();
    }

    @Override
    public void supprimer(ClientId id) {
        clients.remove(id);
    }

    private static Client copie(Client c) {
        return Client.reconstituer(c.id(), c.nom(), c.prenom(), c.dateNaissance(), c.numeroPermis(), c.adresse());
    }
}
