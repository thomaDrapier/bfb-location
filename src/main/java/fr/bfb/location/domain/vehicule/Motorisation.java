package fr.bfb.location.domain.vehicule;

/**
 * Type de motorisation d'un véhicule.
 *
 * <p>Une liste fermée plutôt qu'un texte libre : pas de fautes de frappe, et un filtrage fiable
 * (ex. « tous les véhicules électriques »). Ajouter une motorisation = ajouter une ligne ici.</p>
 */
public enum Motorisation {
    ESSENCE,
    DIESEL,
    HYBRIDE,
    ELECTRIQUE,
    GPL
}
