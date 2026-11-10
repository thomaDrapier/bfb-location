package fr.bfb.location.application.port.sortie;

import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Immatriculation;
import fr.bfb.location.domain.vehicule.Vehicule;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.util.List;
import java.util.Optional;

/** Port de sortie : ce dont l'application a besoin pour conserver et retrouver les véhicules. */
public interface VehiculeRepository {

    /** Crée ou met à jour le véhicule. */
    Vehicule enregistrer(Vehicule vehicule);

    Optional<Vehicule> trouverParId(VehiculeId id);

    /**
     * Charge le véhicule en le réservant pour la transaction en cours : tant qu'elle n'est pas
     * terminée, aucune autre opération ne peut verrouiller ce même véhicule.
     *
     * <p>C'est ce qui empêche la double réservation : si deux personnes louent le même véhicule
     * au même instant, la seconde attend la fin de la première, puis constate que le véhicule
     * est déjà pris. Tous les cas d'usage qui touchent aux contrats d'un véhicule passent par ici.</p>
     */
    Optional<Vehicule> trouverParIdAvecVerrou(VehiculeId id);

    /** Recherche par immatriculation : sert à la règle d'unicité. */
    Optional<Vehicule> trouverParImmatriculation(Immatriculation immatriculation);

    List<Vehicule> listerTous();

    List<Vehicule> listerParEtat(EtatVehicule etat);

    void supprimer(VehiculeId id);
}
