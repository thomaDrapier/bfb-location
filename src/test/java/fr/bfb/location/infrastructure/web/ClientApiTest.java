package fr.bfb.location.infrastructure.web;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class ClientApiTest extends ApiTestSupport {

    @Test
    void creer_un_client_renvoie_201_avec_son_adresse_dans_l_en_tete_location() throws Exception {
        poster("/api/v1/clients", jsonClient("Dupont", "Marie", "1990-04-12", "12 ab 34567"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("/api/v1/clients/")))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.nom").value("Dupont"))
                .andExpect(jsonPath("$.dateNaissance").value("1990-04-12"))
                // Le numéro de permis est renvoyé sous sa forme canonique.
                .andExpect(jsonPath("$.numeroPermis").value("12AB34567"))
                // Le pays n'était pas fourni : valeur par défaut.
                .andExpect(jsonPath("$.adresse.pays").value("France"));
    }

    @Test
    void un_doublon_d_identite_est_refuse_en_409_meme_avec_une_autre_casse() throws Exception {
        creerClient("Dupont", "Marie", "1990-04-12", "12AB34567");

        poster("/api/v1/clients", jsonClient("DUPONT", "marie", "1990-04-12", "99ZZ99999"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CLIENT_DEJA_EXISTANT"))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void un_numero_de_permis_deja_attribue_est_refuse_en_409() throws Exception {
        creerClient("Dupont", "Marie", "1990-04-12", "12AB34567");

        poster("/api/v1/clients", jsonClient("Durand", "Paul", "1980-01-01", "12-AB-34567"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PERMIS_DEJA_ATTRIBUE"));
    }

    @Test
    void une_saisie_incomplete_renvoie_400_avec_la_liste_des_champs_en_erreur() throws Exception {
        poster("/api/v1/clients", """
                { "nom": "", "prenom": "Marie", "numeroPermis": "12AB34567",
                  "adresse": { "rue": "12 rue de la Paix", "codePostal": "75002" } }
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUETE_INVALIDE"))
                .andExpect(jsonPath("$.champs", hasSize(3)))
                .andExpect(jsonPath("$.champs[*].champ",
                        containsInAnyOrder("nom", "dateNaissance", "adresse.ville")));
    }

    @Test
    void un_client_mineur_est_refuse_en_400() throws Exception {
        poster("/api/v1/clients", jsonClient("Petit", "Léo", "2010-01-01", "12AB34567"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CLIENT_MINEUR"));
    }

    @Test
    void un_json_illisible_renvoie_400() throws Exception {
        poster("/api/v1/clients", "{ \"nom\": \"Dupont\", \"dateNaissance\": \"12/04/1990\" }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUETE_ILLISIBLE"));
    }

    @Test
    void un_client_inconnu_renvoie_404_et_un_identifiant_mal_forme_400() throws Exception {
        mvc.perform(get("/api/v1/clients/00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLIENT_INTROUVABLE"));

        mvc.perform(get("/api/v1/clients/pas-un-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAMETRE_INVALIDE"));
    }

    @Test
    void un_client_peut_etre_consulte_liste_modifie_puis_supprime() throws Exception {
        String id = creerClient("Dupont", "Marie", "1990-04-12", "12AB34567");
        creerClient("Benali", "Karim", "1985-11-03", "98ZX76543");

        mvc.perform(get("/api/v1/clients/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prenom").value("Marie"));

        // La liste est triée par nom.
        mvc.perform(get("/api/v1/clients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].nom").value("Benali"))
                .andExpect(jsonPath("$[1].nom").value("Dupont"));

        mvc.perform(put("/api/v1/clients/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(jsonClient("Dupont-Martin", "Marie", "1990-04-12", "12AB34567")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nom").value("Dupont-Martin"));

        mvc.perform(delete("/api/v1/clients/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/clients/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void modifier_un_client_ne_doit_pas_creer_de_doublon() throws Exception {
        creerClient("Dupont", "Marie", "1990-04-12", "12AB34567");
        String idKarim = creerClient("Benali", "Karim", "1985-11-03", "98ZX76543");

        mvc.perform(put("/api/v1/clients/" + idKarim).contentType(MediaType.APPLICATION_JSON)
                        .content(jsonClient("Dupont", "Marie", "1990-04-12", "98ZX76543")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CLIENT_DEJA_EXISTANT"));
    }

    @Test
    void un_client_qui_a_un_contrat_ne_peut_pas_etre_supprime() throws Exception {
        String client = creerClient("Dupont", "Marie", "1990-04-12", "12AB34567");
        String vehicule = creerVehicule("Renault", "Clio", "AB-123-CD");
        creerContrat(client, vehicule, 5, 8);

        mvc.perform(delete("/api/v1/clients/" + client))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("CLIENT_AVEC_CONTRATS"))
                .andExpect(jsonPath("$.instance", endsWith(client)));
    }
}
