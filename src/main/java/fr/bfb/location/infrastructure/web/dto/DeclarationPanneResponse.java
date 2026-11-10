package fr.bfb.location.infrastructure.web.dto;

import fr.bfb.location.application.port.entree.VehiculeUseCases.ResultatPanne;
import java.util.List;

/** Réponse à une déclaration de panne : le véhicule mis à jour et les contrats que la panne a touchés. */
public record DeclarationPanneResponse(
        VehiculeResponse vehicule,
        List<ContratResponse> contratsAnnules,
        List<ContratResponse> contratsInterrompus) {

    public static DeclarationPanneResponse depuis(ResultatPanne resultat) {
        return new DeclarationPanneResponse(
                VehiculeResponse.depuis(resultat.vehicule()),
                ContratResponse.depuisListe(resultat.contratsAnnules()),
                ContratResponse.depuisListe(resultat.contratsInterrompus()));
    }
}
