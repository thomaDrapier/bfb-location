package fr.bfb.location.domain.vehicule;

import fr.bfb.location.domain.commun.DonneeInvalideException;
import fr.bfb.location.domain.commun.RegleMetierException;
import fr.bfb.location.domain.commun.Texte;
import java.time.LocalDate;

/**
 * Un véhicule du parc de location (agrégat du domaine).
 *
 * <p>L'état n'est jamais modifié « à la main » : il n'existe pas de {@code setEtat}. Il ne change
 * que par des actions métier nommées ({@link #declarerEnPanne()}, {@link #partirEnLocation()}…),
 * et chacune vérifie que la transition est autorisée. Le véhicule ne peut donc jamais se
 * retrouver dans un état impossible.</p>
 */
public final class Vehicule {

    private final VehiculeId id;
    private String marque;
    private String modele;
    private Motorisation motorisation;
    private String couleur;
    private Immatriculation immatriculation;
    private LocalDate dateAcquisition;
    private EtatVehicule etat;

    private Vehicule(VehiculeId id) {
        this.id = id;
    }

    /** Fait entrer un nouveau véhicule dans le parc : il est immédiatement disponible. */
    public static Vehicule creer(String marque, String modele, Motorisation motorisation, String couleur,
                                 Immatriculation immatriculation, LocalDate dateAcquisition, LocalDate aujourdhui) {
        Vehicule vehicule = new Vehicule(VehiculeId.generer());
        vehicule.etat = EtatVehicule.DISPONIBLE;
        vehicule.modifier(marque, modele, motorisation, couleur, immatriculation, dateAcquisition, aujourdhui);
        return vehicule;
    }

    /** Reconstruit un véhicule déjà enregistré (appelé par l'adaptateur de persistance). */
    public static Vehicule reconstituer(VehiculeId id, String marque, String modele, Motorisation motorisation,
                                        String couleur, Immatriculation immatriculation,
                                        LocalDate dateAcquisition, EtatVehicule etat) {
        Vehicule vehicule = new Vehicule(Texte.requis(id, "L'identifiant du véhicule"));
        vehicule.marque = marque;
        vehicule.modele = modele;
        vehicule.motorisation = motorisation;
        vehicule.couleur = couleur;
        vehicule.immatriculation = immatriculation;
        vehicule.dateAcquisition = dateAcquisition;
        vehicule.etat = etat;
        return vehicule;
    }

    /** Met à jour la fiche du véhicule. L'état, lui, ne se modifie que par les actions métier. */
    public void modifier(String marque, String modele, Motorisation motorisation, String couleur,
                         Immatriculation immatriculation, LocalDate dateAcquisition, LocalDate aujourdhui) {
        String nouvelleMarque = Texte.obligatoire(marque, "La marque", 100);
        String nouveauModele = Texte.obligatoire(modele, "Le modèle", 100);
        String nouvelleCouleur = Texte.obligatoire(couleur, "La couleur", 50);
        Texte.requis(motorisation, "La motorisation");
        Texte.requis(immatriculation, "Le numéro d'immatriculation");
        Texte.requis(dateAcquisition, "La date d'acquisition");
        if (dateAcquisition.isAfter(aujourdhui)) {
            throw new DonneeInvalideException("La date d'acquisition ne peut pas être dans le futur.");
        }
        this.marque = nouvelleMarque;
        this.modele = nouveauModele;
        this.motorisation = motorisation;
        this.couleur = nouvelleCouleur;
        this.immatriculation = immatriculation;
        this.dateAcquisition = dateAcquisition;
    }

    // ------------------------------------------------------------------ actions métier

    /** Le véhicule tombe en panne : il n'est plus louable, qu'il soit au parc ou chez un client. */
    public void declarerEnPanne() {
        if (etat == EtatVehicule.EN_PANNE) {
            throw new RegleMetierException("VEHICULE_DEJA_EN_PANNE",
                    "Le véhicule " + immatriculation + " est déjà déclaré en panne.");
        }
        etat = EtatVehicule.EN_PANNE;
    }

    /** Le véhicule est réparé : il redevient disponible. */
    public void remettreEnService() {
        if (etat != EtatVehicule.EN_PANNE) {
            throw new RegleMetierException("VEHICULE_PAS_EN_PANNE",
                    "Le véhicule " + immatriculation + " n'est pas en panne : il n'y a rien à remettre en service.");
        }
        etat = EtatVehicule.DISPONIBLE;
    }

    /** Un contrat démarre : le véhicule quitte le parc. */
    public void partirEnLocation() {
        if (etat != EtatVehicule.DISPONIBLE) {
            throw new RegleMetierException("VEHICULE_INDISPONIBLE",
                    "Le véhicule " + immatriculation + " n'est pas disponible (état : " + etat + ").");
        }
        etat = EtatVehicule.EN_LOCATION;
    }

    /** Le client rend le véhicule : il revient au parc. */
    public void revenirDeLocation() {
        if (etat != EtatVehicule.EN_LOCATION) {
            throw new RegleMetierException("VEHICULE_PAS_EN_LOCATION",
                    "Le véhicule " + immatriculation + " n'est pas en location (état : " + etat + ").");
        }
        etat = EtatVehicule.DISPONIBLE;
    }

    // ------------------------------------------------------------------ lecture

    public boolean estDisponible() {
        return etat == EtatVehicule.DISPONIBLE;
    }

    public boolean estEnLocation() {
        return etat == EtatVehicule.EN_LOCATION;
    }

    public boolean estEnPanne() {
        return etat == EtatVehicule.EN_PANNE;
    }

    public VehiculeId id() {
        return id;
    }

    public String marque() {
        return marque;
    }

    public String modele() {
        return modele;
    }

    public Motorisation motorisation() {
        return motorisation;
    }

    public String couleur() {
        return couleur;
    }

    public Immatriculation immatriculation() {
        return immatriculation;
    }

    public LocalDate dateAcquisition() {
        return dateAcquisition;
    }

    public EtatVehicule etat() {
        return etat;
    }

    /** Deux objets Vehicule représentent le même véhicule s'ils ont le même identifiant. */
    @Override
    public boolean equals(Object autre) {
        return autre instanceof Vehicule vehicule && id.equals(vehicule.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "Vehicule[" + id + ", " + immatriculation + ", " + etat + "]";
    }
}
