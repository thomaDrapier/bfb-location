package fr.bfb.location.infrastructure.web.dto;

import fr.bfb.location.application.port.entree.ActualisationContratsUseCase.Rapport;
import java.time.LocalDate;
import java.util.List;

/** Compte rendu du traitement « le temps qui passe » : ce qui a changé, à quelle date. */
public record RapportActualisationResponse(
        LocalDate date,
        List<ContratResponse> contratsDemarres,
        List<ContratResponse> contratsPassesEnRetard,
        List<ContratResponse> contratsAnnules) {

    public static RapportActualisationResponse depuis(Rapport rapport) {
        return new RapportActualisationResponse(
                rapport.date(),
                ContratResponse.depuisListe(rapport.demarres()),
                ContratResponse.depuisListe(rapport.passesEnRetard()),
                ContratResponse.depuisListe(rapport.annules()));
    }
}
