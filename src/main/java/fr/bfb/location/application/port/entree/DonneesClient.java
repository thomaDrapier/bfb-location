package fr.bfb.location.application.port.entree;

import java.time.LocalDate;

/**
 * Informations saisies pour créer ou modifier un client.
 *
 * <p>Ce sont des données brutes (textes, dates) : elles n'ont encore subi aucun contrôle métier.
 * C'est le cas d'usage qui les transforme en objets du domaine, lesquels valident leurs invariants.</p>
 */
public record DonneesClient(
        String nom,
        String prenom,
        LocalDate dateNaissance,
        String numeroPermis,
        String rue,
        String codePostal,
        String ville,
        String pays) {
}
