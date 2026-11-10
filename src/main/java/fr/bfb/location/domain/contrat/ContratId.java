package fr.bfb.location.domain.contrat;

import fr.bfb.location.domain.commun.Texte;
import java.util.UUID;

/** Identifiant d'un contrat de location (c'est « l'identifiant » demandé par le sujet). */
public record ContratId(UUID valeur) {

    public ContratId {
        Texte.requis(valeur, "L'identifiant du contrat");
    }

    public static ContratId generer() {
        return new ContratId(UUID.randomUUID());
    }

    @Override
    public String toString() {
        return valeur.toString();
    }
}
