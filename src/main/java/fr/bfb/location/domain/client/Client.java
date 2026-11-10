package fr.bfb.location.domain.client;

import fr.bfb.location.domain.commun.DonneeInvalideException;
import fr.bfb.location.domain.commun.Texte;
import java.time.LocalDate;
import java.time.Period;

/**
 * Un client : personne physique qui loue des véhicules (agrégat du domaine).
 *
 * <p>La classe protège elle-même ses invariants : il est impossible de construire un client
 * incohérent (sans nom, né dans le futur, mineur…), quel que soit l'appelant.</p>
 *
 * <p>Les règles d'unicité (identité, numéro de permis) ne peuvent pas être vérifiées ici car
 * elles concernent <em>l'ensemble</em> des clients : elles sont contrôlées par le cas d'usage,
 * qui interroge le référentiel, et garanties en dernier ressort par la base de données.</p>
 */
public final class Client {

    /** Règle proposée : il faut être majeur pour signer un contrat de location. */
    public static final int AGE_MINIMUM = 18;

    private final ClientId id;
    private String nom;
    private String prenom;
    private LocalDate dateNaissance;
    private NumeroPermis numeroPermis;
    private Adresse adresse;

    private Client(ClientId id) {
        this.id = id;
    }

    /** Crée un nouveau client. {@code aujourdhui} sert à vérifier l'âge. */
    public static Client creer(String nom, String prenom, LocalDate dateNaissance,
                               NumeroPermis numeroPermis, Adresse adresse, LocalDate aujourdhui) {
        Client client = new Client(ClientId.generer());
        client.modifier(nom, prenom, dateNaissance, numeroPermis, adresse, aujourdhui);
        return client;
    }

    /**
     * Reconstruit un client déjà enregistré (appelé par l'adaptateur de persistance).
     * On ne revérifie pas l'âge : il a été contrôlé le jour de la création.
     */
    public static Client reconstituer(ClientId id, String nom, String prenom, LocalDate dateNaissance,
                                      NumeroPermis numeroPermis, Adresse adresse) {
        Client client = new Client(Texte.requis(id, "L'identifiant du client"));
        client.nom = nom;
        client.prenom = prenom;
        client.dateNaissance = dateNaissance;
        client.numeroPermis = numeroPermis;
        client.adresse = adresse;
        return client;
    }

    /** Met à jour les informations du client en appliquant les mêmes contrôles qu'à la création. */
    public void modifier(String nom, String prenom, LocalDate dateNaissance,
                         NumeroPermis numeroPermis, Adresse adresse, LocalDate aujourdhui) {
        String nouveauNom = Texte.obligatoire(nom, "Le nom", 100);
        String nouveauPrenom = Texte.obligatoire(prenom, "Le prénom", 100);
        Texte.requis(dateNaissance, "La date de naissance");
        Texte.requis(numeroPermis, "Le numéro de permis");
        Texte.requis(adresse, "L'adresse");
        if (dateNaissance.isAfter(aujourdhui)) {
            throw new DonneeInvalideException("La date de naissance ne peut pas être dans le futur.");
        }
        if (Period.between(dateNaissance, aujourdhui).getYears() < AGE_MINIMUM) {
            throw new DonneeInvalideException("CLIENT_MINEUR",
                    "Le client doit avoir au moins " + AGE_MINIMUM + " ans.");
        }
        // Toutes les vérifications sont passées : on peut modifier l'état sans risque d'objet à moitié mis à jour.
        this.nom = nouveauNom;
        this.prenom = nouveauPrenom;
        this.dateNaissance = dateNaissance;
        this.numeroPermis = numeroPermis;
        this.adresse = adresse;
    }

    public ClientId id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    public String prenom() {
        return prenom;
    }

    public LocalDate dateNaissance() {
        return dateNaissance;
    }

    public NumeroPermis numeroPermis() {
        return numeroPermis;
    }

    public Adresse adresse() {
        return adresse;
    }

    /** Nom sous forme comparable (sans casse ni accents), utilisé par la règle d'unicité. */
    public String nomNormalise() {
        return Texte.cleDeComparaison(nom);
    }

    /** Prénom sous forme comparable (sans casse ni accents), utilisé par la règle d'unicité. */
    public String prenomNormalise() {
        return Texte.cleDeComparaison(prenom);
    }

    /** Deux objets Client représentent le même client s'ils ont le même identifiant. */
    @Override
    public boolean equals(Object autre) {
        return autre instanceof Client client && id.equals(client.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "Client[" + id + ", " + prenom + " " + nom + "]";
    }
}
