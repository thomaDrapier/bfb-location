package fr.bfb.location.infrastructure.web;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class VehiculeApiTest extends ApiTestSupport {

    @Test
    void un_vehicule_cree_est_disponible_et_sa_plaque_est_normalisee() throws Exception {
        poster("/api/v1/vehicules", jsonVehicule("Renault", "Clio", "ab 123 cd"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.immatriculation").value("AB-123-CD"))
                .andExpect(jsonPath("$.motorisation").value("ESSENCE"))
                .andExpect(jsonPath("$.etat").value("DISPONIBLE"));
    }

    @Test
    void une_immatriculation_deja_utilisee_est_refusee_en_409() throws Exception {
        creerVehicule("Renault", "Clio", "AB-123-CD");

        poster("/api/v1/vehicules", jsonVehicule("Peugeot", "308", "ab123cd"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IMMATRICULATION_DEJA_UTILISEE"));
    }

    @Test
    void une_motorisation_inconnue_renvoie_400() throws Exception {
        poster("/api/v1/vehicules", jsonVehicule("Renault", "Clio", "AB-123-CD").replace("ESSENCE", "VAPEUR"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUETE_ILLISIBLE"));
    }

    @Test
    void la_fiche_se_modifie_mais_pas_l_etat() throws Exception {
        String id = creerVehicule("Renault", "Clio", "AB-123-CD");

        mvc.perform(put("/api/v1/vehicules/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(jsonVehicule("Renault", "Clio V", "AB-123-CD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modele").value("Clio V"))
                .andExpect(jsonPath("$.etat").value("DISPONIBLE"));
    }

    @Test
    void panne_puis_remise_en_service() throws Exception {
        String id = creerVehicule("Renault", "Clio", "AB-123-CD");

        poster("/api/v1/vehicules/" + id + "/panne")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicule.etat").value("EN_PANNE"))
                .andExpect(jsonPath("$.contratsAnnules", hasSize(0)));

        // Déclarer deux fois la même panne n'a pas de sens.
        poster("/api/v1/vehicules/" + id + "/panne")
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("VEHICULE_DEJA_EN_PANNE"));

        mvc.perform(get("/api/v1/vehicules").param("etat", "EN_PANNE"))
                .andExpect(jsonPath("$", hasSize(1)));

        poster("/api/v1/vehicules/" + id + "/remise-en-service")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.etat").value("DISPONIBLE"));
    }

    @Test
    void la_liste_des_vehicules_louables_tient_compte_des_contrats_et_des_pannes() throws Exception {
        String client = creerClient("Dupont", "Marie", "1990-04-12", "12AB34567");
        String clio = creerVehicule("Renault", "Clio", "AB-123-CD");
        String peugeot = creerVehicule("Peugeot", "308", "EF-456-GH");
        creerVehicule("Toyota", "Yaris", "MN-012-OP");
        creerContrat(client, clio, 5, 8);
        poster("/api/v1/vehicules/" + peugeot + "/panne").andExpect(status().isOk());

        mvc.perform(get("/api/v1/vehicules/disponibles").param("dateDebut", jour(7)).param("dateFin", jour(10)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].immatriculation").value("MN-012-OP"));

        mvc.perform(get("/api/v1/vehicules/disponibles").param("dateDebut", jour(9)).param("dateFin", jour(12)))
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void les_parametres_de_recherche_sont_controles() throws Exception {
        mvc.perform(get("/api/v1/vehicules/disponibles").param("dateDebut", jour(7)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAMETRE_MANQUANT"));

        mvc.perform(get("/api/v1/vehicules/disponibles").param("dateDebut", jour(7)).param("dateFin", jour(3)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERIODE_INVALIDE"));

        mvc.perform(get("/api/v1/vehicules").param("etat", "VOLE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAMETRE_INVALIDE"));
    }

    @Test
    void un_vehicule_sans_contrat_peut_etre_retire_du_parc() throws Exception {
        String id = creerVehicule("Renault", "Clio", "AB-123-CD");

        mvc.perform(delete("/api/v1/vehicules/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/vehicules/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VEHICULE_INTROUVABLE"));
    }
}
