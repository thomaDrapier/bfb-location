package fr.bfb.location.application.port.sortie;

import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.client.NumeroPermis;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Port de sortie : ce dont l'application a besoin pour conserver et retrouver les clients.
 *
 * <p>C'est une simple interface exprimée avec les mots du métier. L'application ne sait pas
 * (et ne veut pas savoir) si les clients sont rangés dans une base SQL, un fichier ou la
 * mémoire : c'est l'affaire de l'adaptateur qui implémente ce port.</p>
 */
public interface ClientRepository {

    /** Crée ou met à jour le client. */
    Client enregistrer(Client client);

    Optional<Client> trouverParId(ClientId id);

    /** Recherche par identité (nom et prénom sous leur forme normalisée) : sert à la règle d'unicité. */
    Optional<Client> trouverParIdentite(String nomNormalise, String prenomNormalise, LocalDate dateNaissance);

    /** Recherche par numéro de permis : sert à la règle « un permis = un seul client ». */
    Optional<Client> trouverParNumeroPermis(NumeroPermis numeroPermis);

    List<Client> listerTous();

    void supprimer(ClientId id);
}
