package fr.bfb.location.domain.vehicule;

/**
 * État d'un véhicule du parc.
 *
 * <pre>
 *   DISPONIBLE ──(un contrat démarre)──▶ EN_LOCATION
 *   EN_LOCATION ──(le véhicule est rendu)──▶ DISPONIBLE
 *   DISPONIBLE ou EN_LOCATION ──(panne déclarée)──▶ EN_PANNE
 *   EN_PANNE ──(remise en service)──▶ DISPONIBLE
 * </pre>
 */
public enum EtatVehicule {
    /** Au parc, prêt à partir. */
    DISPONIBLE,
    /** Entre les mains d'un client (un contrat est en cours ou en retard). */
    EN_LOCATION,
    /** Immobilisé : ne peut pas être loué tant qu'il n'est pas remis en service. */
    EN_PANNE
}
