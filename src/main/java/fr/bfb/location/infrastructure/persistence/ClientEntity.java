package fr.bfb.location.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Image d'un client telle qu'elle est rangée en base (table {@code client}).
 *
 * <p>Cette classe est volontairement distincte de {@code Client} (le domaine) : les annotations
 * JPA et les contraintes de la base restent ici, dans l'adaptateur. Si le schéma change, le
 * métier n'est pas touché ; si le métier change, on adapte la traduction dans
 * {@link ClientRepositoryAdapter}.</p>
 *
 * <p>Les champs sont visibles uniquement dans ce paquet : seul l'adaptateur les manipule.</p>
 */
@Entity
@Table(name = "client")
class ClientEntity {

    @Id
    UUID id;

    /** Numéro de version géré par JPA : détecte deux modifications simultanées de la même ligne. */
    @Version
    Long version;

    @Column(nullable = false)
    String nom;

    @Column(nullable = false)
    String prenom;

    /** Nom sans casse ni accents : sert à la contrainte d'unicité (nom, prénom, date de naissance). */
    @Column(name = "nom_normalise", nullable = false)
    String nomNormalise;

    @Column(name = "prenom_normalise", nullable = false)
    String prenomNormalise;

    @Column(name = "date_naissance", nullable = false)
    LocalDate dateNaissance;

    @Column(name = "numero_permis", nullable = false)
    String numeroPermis;

    @Column(name = "adresse_rue", nullable = false)
    String adresseRue;

    @Column(name = "adresse_code_postal", nullable = false)
    String adresseCodePostal;

    @Column(name = "adresse_ville", nullable = false)
    String adresseVille;

    @Column(name = "adresse_pays", nullable = false)
    String adressePays;

    /** Constructeur sans argument exigé par JPA. */
    protected ClientEntity() {
    }
}
