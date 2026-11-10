package fr.bfb.location.application.port.sortie;

import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.ContratId;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.contrat.FiltreContrats;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.util.List;
import java.util.Optional;

/** Port de sortie : ce dont l'application a besoin pour conserver et retrouver les contrats. */
public interface ContratRepository {

    /** Crée ou met à jour le contrat. */
    Contrat enregistrer(Contrat contrat);

    Optional<Contrat> trouverParId(ContratId id);

    /** Contrats correspondant au filtre, du plus ancien au plus récent (par date de début). */
    List<Contrat> rechercher(FiltreContrats filtre);

    /** Contrats dans un état donné, triés par date de début. */
    List<Contrat> listerParEtat(EtatContrat etat);

    /** Contrats actifs (en attente, en cours, en retard) d'un véhicule : ceux qui comptent pour sa disponibilité. */
    List<Contrat> listerActifsDuVehicule(VehiculeId vehiculeId);

    /** Tous les contrats actifs du parc (pour calculer les véhicules libres sur une période). */
    List<Contrat> listerActifs();

    boolean existePourClient(ClientId clientId);

    boolean existePourVehicule(VehiculeId vehiculeId);
}
