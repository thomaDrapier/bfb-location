package fr.bfb.location.domain.contrat;

import java.util.Set;

/**
 * États d'un contrat de location et transitions autorisées (machine à états).
 *
 * <pre>
 *                  ┌──────────▶ ANNULE
 *                  │
 *   EN_ATTENTE ────┴──▶ EN_COURS ──────────────▶ TERMINE
 *                           │                       ▲
 *                           └──▶ EN_RETARD ─────────┘
 * </pre>
 *
 * <p>{@code TERMINE} et {@code ANNULE} sont des états finaux : on n'en sort plus.
 * Tout le reste du code s'appuie sur {@link #peutPasserA(EtatContrat)} : il n'existe
 * qu'un seul endroit où les transitions sont décrites.</p>
 */
public enum EtatContrat {
    /** Réservé : la date de début n'est pas encore arrivée. */
    EN_ATTENTE,
    /** Le client a le véhicule et la date de fin n'est pas dépassée. */
    EN_COURS,
    /** Le véhicule a été rendu. */
    TERMINE,
    /** La date de fin est dépassée et le véhicule n'a pas été rendu. */
    EN_RETARD,
    /** La location n'aura pas lieu (demande du client, panne, véhicule non rendu à temps…). */
    ANNULE;

    /** Indique si l'on a le droit de passer de cet état à l'état {@code cible}. */
    public boolean peutPasserA(EtatContrat cible) {
        return transitionsPossibles().contains(cible);
    }

    private Set<EtatContrat> transitionsPossibles() {
        return switch (this) {
            case EN_ATTENTE -> Set.of(EN_COURS, ANNULE);
            case EN_COURS -> Set.of(EN_RETARD, TERMINE);
            case EN_RETARD -> Set.of(TERMINE);
            case TERMINE, ANNULE -> Set.of();
        };
    }

    /** Un contrat actif mobilise (ou va mobiliser) le véhicule : il compte dans le calcul des disponibilités. */
    public boolean estActif() {
        return this == EN_ATTENTE || this == EN_COURS || this == EN_RETARD;
    }

    /** Le véhicule est physiquement chez le client. */
    public boolean vehiculeChezLeClient() {
        return this == EN_COURS || this == EN_RETARD;
    }
}
