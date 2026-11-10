package fr.bfb.location.application.service;

import fr.bfb.location.application.port.entree.ClientUseCases;
import fr.bfb.location.application.port.entree.DonneesClient;
import fr.bfb.location.application.port.sortie.ClientRepository;
import fr.bfb.location.application.port.sortie.ContratRepository;
import fr.bfb.location.application.port.sortie.Horloge;
import fr.bfb.location.domain.client.Adresse;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.client.NumeroPermis;
import fr.bfb.location.domain.commun.ConflitException;
import fr.bfb.location.domain.commun.IntrouvableException;
import fr.bfb.location.domain.commun.RegleMetierException;
import java.util.List;

/**
 * Cas d'usage des clients.
 *
 * <p>Un service applicatif ne contient pas de règle métier « de fond » : il <em>orchestre</em>.
 * Il charge les objets du domaine, leur demande de faire le travail, puis les enregistre.
 * Remarquez qu'il n'y a ici aucune annotation ni aucun import Spring : cette classe est du
 * Java pur, assemblée par la couche infrastructure.</p>
 */
public class ClientService implements ClientUseCases {

    private final ClientRepository clients;
    private final ContratRepository contrats;
    private final Horloge horloge;

    public ClientService(ClientRepository clients, ContratRepository contrats, Horloge horloge) {
        this.clients = clients;
        this.contrats = contrats;
        this.horloge = horloge;
    }

    @Override
    public Client creer(DonneesClient donnees) {
        Client client = Client.creer(donnees.nom(), donnees.prenom(), donnees.dateNaissance(),
                new NumeroPermis(donnees.numeroPermis()), adresse(donnees), horloge.aujourdhui());
        verifierUnicite(client);
        return clients.enregistrer(client);
    }

    @Override
    public Client modifier(ClientId id, DonneesClient donnees) {
        Client client = trouver(id);
        client.modifier(donnees.nom(), donnees.prenom(), donnees.dateNaissance(),
                new NumeroPermis(donnees.numeroPermis()), adresse(donnees), horloge.aujourdhui());
        verifierUnicite(client);
        return clients.enregistrer(client);
    }

    @Override
    public Client trouver(ClientId id) {
        return clients.trouverParId(id).orElseThrow(() ->
                new IntrouvableException("CLIENT_INTROUVABLE", "Aucun client ne porte l'identifiant " + id + "."));
    }

    @Override
    public List<Client> lister() {
        return clients.listerTous();
    }

    @Override
    public void supprimer(ClientId id) {
        Client client = trouver(id);
        if (contrats.existePourClient(id)) {
            throw new RegleMetierException("CLIENT_AVEC_CONTRATS",
                    "Le client " + client.prenom() + " " + client.nom()
                            + " possède des contrats : il ne peut pas être supprimé.");
        }
        clients.supprimer(id);
    }

    /**
     * Règles du sujet :
     * « un client doit être unique (nom, prénom, date de naissance) » et
     * « deux clients distincts ne peuvent pas avoir le même numéro de permis ».
     *
     * <p>Le filtre sur l'identifiant évite qu'un client entre en conflit avec lui-même lors d'une modification.</p>
     */
    private void verifierUnicite(Client client) {
        clients.trouverParIdentite(client.nomNormalise(), client.prenomNormalise(), client.dateNaissance())
                .filter(existant -> !existant.id().equals(client.id()))
                .ifPresent(existant -> {
                    throw new ConflitException("CLIENT_DEJA_EXISTANT",
                            "Un client nommé " + existant.prenom() + " " + existant.nom() + " et né le "
                                    + existant.dateNaissance() + " existe déjà.");
                });
        clients.trouverParNumeroPermis(client.numeroPermis())
                .filter(existant -> !existant.id().equals(client.id()))
                .ifPresent(existant -> {
                    throw new ConflitException("PERMIS_DEJA_ATTRIBUE",
                            "Le numéro de permis " + client.numeroPermis() + " appartient déjà à un autre client.");
                });
    }

    private static Adresse adresse(DonneesClient donnees) {
        return new Adresse(donnees.rue(), donnees.codePostal(), donnees.ville(), donnees.pays());
    }
}
