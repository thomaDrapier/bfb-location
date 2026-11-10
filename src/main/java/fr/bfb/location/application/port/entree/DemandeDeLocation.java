package fr.bfb.location.application.port.entree;

import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.time.LocalDate;

/** Demande de création d'un contrat : qui loue quoi, du {@code dateDebut} au {@code dateFin} inclus. */
public record DemandeDeLocation(ClientId clientId, VehiculeId vehiculeId, LocalDate dateDebut, LocalDate dateFin) {
}
