package fr.bfb.location.application.port.entree;

import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.ContratId;
import fr.bfb.location.domain.contrat.FiltreContrats;
import java.util.List;

/** Port d'entrée : les actions qu'un utilisateur peut faire sur les contrats de location. */
public interface ContratUseCases {

    /**
     * Crée un contrat de location.
     * Refusé si le véhicule est en panne ou déjà réservé sur la période.
     * Si la location commence aujourd'hui, le contrat démarre immédiatement.
     */
    Contrat creer(DemandeDeLocation demande);

    Contrat trouver(ContratId id);

    List<Contrat> rechercher(FiltreContrats filtre);

    /** Annule un contrat encore en attente. {@code motif} est facultatif. */
    Contrat annuler(ContratId id, String motif);

    /** Le client rend le véhicule : le contrat est terminé et le véhicule redevient disponible. */
    Contrat restituer(ContratId id);
}
