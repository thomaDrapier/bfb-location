package fr.bfb.location.application.port.entree;

import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.Periode;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Vehicule;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.util.List;

/** Port d'entrée : tout ce que le monde extérieur peut demander à propos des véhicules. */
public interface VehiculeUseCases {

    /** Ajoute un véhicule au parc. Refusé si l'immatriculation existe déjà. */
    Vehicule creer(DonneesVehicule donnees);

    /** Modifie la fiche d'un véhicule (pas son état), en revérifiant l'unicité de l'immatriculation. */
    Vehicule modifier(VehiculeId id, DonneesVehicule donnees);

    Vehicule trouver(VehiculeId id);

    /** Liste les véhicules ; {@code etat} est facultatif ({@code null} = tous). */
    List<Vehicule> lister(EtatVehicule etat);

    /** Liste les véhicules que l'on peut louer sur toute la période demandée. */
    List<Vehicule> listerLouables(Periode periode);

    /**
     * Déclare le véhicule en panne et applique les conséquences sur ses contrats :
     * ceux en attente sont annulés, celui en cours (ou en retard) est clôturé.
     */
    ResultatPanne declarerEnPanne(VehiculeId id);

    /** Le véhicule est réparé : il redevient disponible. */
    Vehicule remettreEnService(VehiculeId id);

    /** Retire un véhicule du parc. Refusé s'il possède des contrats (on ne casse pas l'historique). */
    void supprimer(VehiculeId id);

    /** Ce qu'a provoqué une déclaration de panne. */
    record ResultatPanne(Vehicule vehicule, List<Contrat> contratsAnnules, List<Contrat> contratsInterrompus) {
    }
}
