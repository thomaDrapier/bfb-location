package fr.bfb.location.infrastructure.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.EtatContrat;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Représentation JSON d'un contrat renvoyée par l'API.
 * Les champs vides ({@code dateRetourEffective}, {@code motifCloture}) ne sont pas écrits dans le JSON.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ContratResponse(
        UUID id,
        UUID clientId,
        UUID vehiculeId,
        LocalDate dateDebut,
        LocalDate dateFin,
        EtatContrat etat,
        LocalDate dateRetourEffective,
        String motifCloture) {

    public static ContratResponse depuis(Contrat contrat) {
        return new ContratResponse(contrat.id().valeur(), contrat.clientId().valeur(), contrat.vehiculeId().valeur(),
                contrat.periode().debut(), contrat.periode().fin(), contrat.etat(),
                contrat.dateRetourEffective(), contrat.motifCloture());
    }

    public static List<ContratResponse> depuisListe(List<Contrat> contrats) {
        return contrats.stream().map(ContratResponse::depuis).toList();
    }
}
