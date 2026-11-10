package fr.bfb.location.domain.client;

import fr.bfb.location.domain.commun.Texte;

/**
 * Adresse postale d'un client (objet-valeur).
 *
 * <p>Le sujet parle simplement d'« une adresse ». La découper en champs dès maintenant coûte
 * peu et évite une reprise de données plus tard (recherche par ville, courrier, facturation…).</p>
 */
public record Adresse(String rue, String codePostal, String ville, String pays) {

    public static final String PAYS_PAR_DEFAUT = "France";

    public Adresse {
        rue = Texte.obligatoire(rue, "La rue de l'adresse", 255);
        codePostal = Texte.obligatoire(codePostal, "Le code postal", 10);
        ville = Texte.obligatoire(ville, "La ville", 100);
        pays = (pays == null || pays.isBlank()) ? PAYS_PAR_DEFAUT : Texte.obligatoire(pays, "Le pays", 100);
    }
}
