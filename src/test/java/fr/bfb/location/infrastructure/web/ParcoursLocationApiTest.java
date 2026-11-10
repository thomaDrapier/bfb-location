package fr.bfb.location.infrastructure.web;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Les règles métier du sujet, rejouées de bout en bout à travers l'API REST et la vraie base.
 * Chaque test correspond à une phrase du cahier des charges.
 */
class ParcoursLocationApiTest extends ApiTestSupport {

    private String marie;
    private String karim;
    private String clio;
    private String peugeot;

    @BeforeEach
    void preparerLeParcEtLesClients() throws Exception {
        marie = creerClient("Dupont", "Marie", "1990-04-12", "12AB34567");
        karim = creerClient("Benali", "Karim", "1985-11-03", "98ZX76543");
        clio = creerVehicule("Renault", "Clio", "AB-123-CD");
        peugeot = creerVehicule("Peugeot", "308", "EF-456-GH");
    }

    @Test
    void un_contrat_lie_un_client_et_un_vehicule() throws Exception {
        poster("/api/v1/contrats", jsonContrat(marie, clio, jour(5), jour(8)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.clientId").value(marie))
                .andExpect(jsonPath("$.vehiculeId").value(clio))
                .andExpect(jsonPath("$.dateDebut").value(jour(5)))
                .andExpect(jsonPath("$.dateFin").value(jour(8)))
                .andExpect(jsonPath("$.etat").value("EN_ATTENTE"))
                // Les champs vides ne sont pas écrits dans le JSON.
                .andExpect(jsonPath("$.motifCloture").doesNotExist());
    }

    @Test
    void un_vehicule_ne_peut_etre_loue_que_par_un_seul_client_sur_une_periode_donnee() throws Exception {
        creerContrat(marie, clio, 5, 8);

        poster("/api/v1/contrats", jsonContrat(karim, clio, jour(8), jour(10)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VEHICULE_DEJA_LOUE"));

        // Dès le lendemain de la fin du premier contrat, le véhicule est de nouveau réservable.
        poster("/api/v1/contrats", jsonContrat(karim, clio, jour(9), jour(10)))
                .andExpect(status().isCreated());
    }

    @Test
    void un_client_peut_louer_plusieurs_vehicules_sur_la_meme_periode() throws Exception {
        creerContrat(marie, clio, 5, 8);

        poster("/api/v1/contrats", jsonContrat(marie, peugeot, jour(5), jour(8)))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/contrats").param("clientId", marie))
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void un_vehicule_en_panne_ne_peut_pas_etre_loue() throws Exception {
        poster("/api/v1/vehicules/" + clio + "/panne").andExpect(status().isOk());

        poster("/api/v1/contrats", jsonContrat(marie, clio, jour(5), jour(8)))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("VEHICULE_EN_PANNE"));
    }

    @Test
    void declarer_une_panne_annule_automatiquement_les_contrats_en_attente() throws Exception {
        String premier = creerContrat(marie, clio, 5, 8);
        String second = creerContrat(karim, clio, 10, 12);
        String surLaPeugeot = creerContrat(marie, peugeot, 5, 8);

        poster("/api/v1/vehicules/" + clio + "/panne")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicule.etat").value("EN_PANNE"))
                .andExpect(jsonPath("$.contratsAnnules", hasSize(2)))
                .andExpect(jsonPath("$.contratsInterrompus", hasSize(0)));

        mvc.perform(get("/api/v1/contrats/" + premier)).andExpect(jsonPath("$.etat").value("ANNULE"));
        mvc.perform(get("/api/v1/contrats/" + second))
                .andExpect(jsonPath("$.etat").value("ANNULE"))
                .andExpect(jsonPath("$.motifCloture").isNotEmpty());
        // Le contrat de l'autre véhicule n'est pas concerné.
        mvc.perform(get("/api/v1/contrats/" + surLaPeugeot)).andExpect(jsonPath("$.etat").value("EN_ATTENTE"));
    }

    @Test
    void un_vehicule_non_ramene_fait_passer_le_contrat_en_retard_puis_annule_le_contrat_suivant() throws Exception {
        // Marie prend la Clio aujourd'hui pour 4 jours (J à J+3) ; Karim l'a réservée de J+6 à J+9.
        String deMarie = creerContrat(marie, clio, 0, 3);
        String deKarim = creerContrat(karim, clio, 6, 9);
        mvc.perform(get("/api/v1/contrats/" + deMarie)).andExpect(jsonPath("$.etat").value("EN_COURS"));
        mvc.perform(get("/api/v1/vehicules/" + clio)).andExpect(jsonPath("$.etat").value("EN_LOCATION"));

        // J+3 : dernier jour prévu, rien à signaler.
        allerAuJour(3)
                .andExpect(jsonPath("$.contratsPassesEnRetard", hasSize(0)))
                .andExpect(jsonPath("$.contratsAnnules", hasSize(0)));

        // J+4 : Marie n'a pas rendu la Clio -> son contrat passe EN_RETARD.
        allerAuJour(4)
                .andExpect(jsonPath("$.date").value(jour(4)))
                .andExpect(jsonPath("$.contratsPassesEnRetard", hasSize(1)))
                .andExpect(jsonPath("$.contratsPassesEnRetard[0].id").value(deMarie));
        mvc.perform(get("/api/v1/contrats/" + deKarim)).andExpect(jsonPath("$.etat").value("EN_ATTENTE"));

        // J+6 : le retard s'éternise et empêche le contrat de Karim de démarrer -> ANNULE.
        allerAuJour(6)
                .andExpect(jsonPath("$.contratsAnnules", hasSize(1)))
                .andExpect(jsonPath("$.contratsAnnules[0].id").value(deKarim));
        mvc.perform(get("/api/v1/contrats").param("etat", "EN_RETARD")).andExpect(jsonPath("$", hasSize(1)));

        // J+7 : Marie rend enfin la Clio -> contrat TERMINE, véhicule de nouveau DISPONIBLE.
        allerAuJour(7);
        poster("/api/v1/contrats/" + deMarie + "/restitution")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.etat").value("TERMINE"))
                .andExpect(jsonPath("$.dateRetourEffective").value(jour(7)));
        mvc.perform(get("/api/v1/vehicules/" + clio)).andExpect(jsonPath("$.etat").value("DISPONIBLE"));
    }

    @Test
    void un_contrat_en_attente_demarre_tout_seul_le_jour_venu() throws Exception {
        String contrat = creerContrat(marie, clio, 5, 8);

        allerAuJour(5)
                .andExpect(jsonPath("$.contratsDemarres", hasSize(1)))
                .andExpect(jsonPath("$.contratsDemarres[0].id").value(contrat));

        mvc.perform(get("/api/v1/contrats/" + contrat)).andExpect(jsonPath("$.etat").value("EN_COURS"));
        mvc.perform(get("/api/v1/vehicules/" + clio)).andExpect(jsonPath("$.etat").value("EN_LOCATION"));
    }

    @Test
    void le_traitement_du_temps_qui_passe_peut_etre_declenche_a_la_demande_et_rejoue_sans_effet() throws Exception {
        creerContrat(marie, clio, 0, 3);
        horloge.reglerSur(JOUR_J.plusDays(4));

        poster("/api/v1/contrats/actualisation")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contratsPassesEnRetard", hasSize(1)));
        poster("/api/v1/contrats/actualisation")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contratsPassesEnRetard", hasSize(0)));
    }

    @Test
    void un_contrat_en_attente_peut_etre_annule_mais_pas_un_contrat_en_cours() throws Exception {
        String enAttente = creerContrat(marie, clio, 5, 8);
        String enCours = creerContrat(karim, peugeot, 0, 3);

        poster("/api/v1/contrats/" + enAttente + "/annulation", "{ \"motif\": \"Changement de dates\" }")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.etat").value("ANNULE"))
                .andExpect(jsonPath("$.motifCloture").value("Changement de dates"));

        // Le corps de la requête est facultatif ; mais un contrat en cours ne s'annule pas.
        poster("/api/v1/contrats/" + enCours + "/annulation")
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("TRANSITION_CONTRAT_INTERDITE"));
    }

    @Test
    void les_demandes_incoherentes_sont_refusees() throws Exception {
        // Dates inversées.
        poster("/api/v1/contrats", jsonContrat(marie, clio, jour(8), jour(5)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"));
        // Début dans le passé.
        poster("/api/v1/contrats", jsonContrat(marie, clio, jour(-1), jour(5)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CONTRAT_DANS_LE_PASSE"));
        // Client inexistant.
        poster("/api/v1/contrats", jsonContrat("00000000-0000-0000-0000-000000000000", clio, jour(5), jour(8)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLIENT_INTROUVABLE"));
        // Champs manquants.
        poster("/api/v1/contrats", "{ \"clientId\": \"" + marie + "\" }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.champs", hasSize(3)));
        // Restitution d'un véhicule qui n'est pas parti.
        String enAttente = creerContrat(marie, clio, 5, 8);
        poster("/api/v1/contrats/" + enAttente + "/restitution")
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("TRANSITION_CONTRAT_INTERDITE"));
    }
}
