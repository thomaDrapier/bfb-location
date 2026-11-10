package fr.bfb.location.domain.contrat;

import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.vehicule.VehiculeId;

/**
 * Critères de recherche de contrats. Chaque critère est facultatif : {@code null} signifie
 * « peu importe ». Les critères renseignés se cumulent (ET logique).
 */
public record FiltreContrats(EtatContrat etat, ClientId clientId, VehiculeId vehiculeId) {

    /** Aucun critère : tous les contrats. */
    public static FiltreContrats aucun() {
        return new FiltreContrats(null, null, null);
    }

    /** Indique si un contrat correspond à tous les critères renseignés. */
    public boolean accepte(Contrat contrat) {
        return (etat == null || etat == contrat.etat())
                && (clientId == null || clientId.equals(contrat.clientId()))
                && (vehiculeId == null || vehiculeId.equals(contrat.vehiculeId()));
    }
}
