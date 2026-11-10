package fr.bfb.location.domain.contrat;

import fr.bfb.location.domain.commun.ConflitException;
import fr.bfb.location.domain.commun.RegleMetierException;
import fr.bfb.location.domain.vehicule.Vehicule;
import java.time.LocalDate;
import java.util.Collection;

/**
 * Service du domaine : décide si un véhicule peut être loué sur une période.
 *
 * <p>Cette règle concerne à la fois un véhicule et <em>plusieurs</em> contrats : elle
 * n'appartient donc à aucun agrégat en particulier, d'où ce service dédié. Il ne fait que du
 * calcul (aucun accès à la base) : on lui fournit les contrats, il répond. Il est ainsi
 * testable en quelques millisecondes, sans base de données ni framework.</p>
 */
public final class DisponibiliteVehicule {

    private DisponibiliteVehicule() {
    }

    /**
     * Vérifie les deux règles du sujet et lève une exception explicite si l'une est violée :
     * <ol>
     *   <li>un véhicule en panne ne peut pas être loué ;</li>
     *   <li>un véhicule ne peut être loué que par un seul client sur une période donnée.</li>
     * </ol>
     *
     * @param contratsDuVehicule les contrats existants de ce véhicule
     */
    public static void verifier(Vehicule vehicule, Periode demandee,
                                Collection<Contrat> contratsDuVehicule, LocalDate aujourdhui) {
        if (vehicule.estEnPanne()) {
            throw new RegleMetierException("VEHICULE_EN_PANNE",
                    "Le véhicule " + vehicule.immatriculation() + " est en panne : il ne peut pas être loué.");
        }
        for (Contrat contrat : contratsDuVehicule) {
            if (contrat.occupeLeVehiculeSur(demandee, aujourdhui)) {
                throw new ConflitException("VEHICULE_DEJA_LOUE",
                        "Le véhicule " + vehicule.immatriculation() + " est déjà réservé " + contrat.periode()
                                + " (contrat " + contrat.id() + ", état " + contrat.etat() + ").");
            }
        }
    }

    /** Même question que {@link #verifier}, mais avec une réponse oui/non (utile pour lister les véhicules libres). */
    public static boolean estLouable(Vehicule vehicule, Periode demandee,
                                     Collection<Contrat> contratsDuVehicule, LocalDate aujourdhui) {
        return !vehicule.estEnPanne()
                && contratsDuVehicule.stream().noneMatch(c -> c.occupeLeVehiculeSur(demandee, aujourdhui));
    }
}
