package fr.bfb.location.infrastructure.persistence;

import fr.bfb.location.application.port.sortie.ClientRepository;
import fr.bfb.location.domain.client.Adresse;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.client.NumeroPermis;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * Adaptateur de sortie : réalise le port {@link ClientRepository} avec JPA et une base SQL.
 *
 * <p>Son rôle est celui d'un traducteur : il convertit les objets du domaine en lignes de table
 * et inversement. Remplacer la base de données revient à écrire un autre adaptateur ;
 * ni le domaine ni les cas d'usage ne changent.</p>
 */
@Repository
class ClientRepositoryAdapter implements ClientRepository {

    private final ClientJpaRepository jpa;

    ClientRepositoryAdapter(ClientJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Client enregistrer(Client client) {
        // Si le client existe déjà, on récupère sa ligne (avec son numéro de version) et on la met à jour ;
        // sinon on en prépare une nouvelle.
        ClientEntity ligne = jpa.findById(client.id().valeur()).orElseGet(ClientEntity::new);
        ligne.id = client.id().valeur();
        ligne.nom = client.nom();
        ligne.prenom = client.prenom();
        ligne.nomNormalise = client.nomNormalise();
        ligne.prenomNormalise = client.prenomNormalise();
        ligne.dateNaissance = client.dateNaissance();
        ligne.numeroPermis = client.numeroPermis().valeur();
        ligne.adresseRue = client.adresse().rue();
        ligne.adresseCodePostal = client.adresse().codePostal();
        ligne.adresseVille = client.adresse().ville();
        ligne.adressePays = client.adresse().pays();
        jpa.save(ligne);
        return client;
    }

    @Override
    public Optional<Client> trouverParId(ClientId id) {
        return jpa.findById(id.valeur()).map(ClientRepositoryAdapter::versDomaine);
    }

    @Override
    public Optional<Client> trouverParIdentite(String nomNormalise, String prenomNormalise, LocalDate dateNaissance) {
        return jpa.findByNomNormaliseAndPrenomNormaliseAndDateNaissance(nomNormalise, prenomNormalise, dateNaissance)
                .map(ClientRepositoryAdapter::versDomaine);
    }

    @Override
    public Optional<Client> trouverParNumeroPermis(NumeroPermis numeroPermis) {
        return jpa.findByNumeroPermis(numeroPermis.valeur()).map(ClientRepositoryAdapter::versDomaine);
    }

    @Override
    public List<Client> listerTous() {
        return jpa.findAllByOrderByNomNormaliseAscPrenomNormaliseAsc().stream()
                .map(ClientRepositoryAdapter::versDomaine)
                .toList();
    }

    @Override
    public void supprimer(ClientId id) {
        jpa.deleteById(id.valeur());
    }

    private static Client versDomaine(ClientEntity ligne) {
        return Client.reconstituer(
                new ClientId(ligne.id),
                ligne.nom,
                ligne.prenom,
                ligne.dateNaissance,
                new NumeroPermis(ligne.numeroPermis),
                new Adresse(ligne.adresseRue, ligne.adresseCodePostal, ligne.adresseVille, ligne.adressePays));
    }
}
