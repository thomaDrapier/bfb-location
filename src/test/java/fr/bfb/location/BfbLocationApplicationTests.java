package fr.bfb.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import fr.bfb.location.application.port.sortie.Horloge;
import fr.bfb.location.infrastructure.horloge.HorlogeSysteme;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * L'application démarre avec sa configuration normale (seule la base est remplacée par une base
 * en mémoire, pour ne pas écrire de fichier pendant les tests).
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:bfb-config-normale;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class BfbLocationApplicationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Horloge horloge;

    @Test
    void l_application_demarre_et_se_declare_en_bonne_sante() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void en_configuration_normale_l_horloge_est_la_vraie_et_ne_peut_pas_etre_reglee() throws Exception {
        assertThat(horloge).isInstanceOf(HorlogeSysteme.class);

        // L'outil de « voyage dans le temps » n'existe pas hors du profil de démonstration.
        mvc.perform(get("/api/v1/demo/horloge")).andExpect(status().isNotFound());
    }

    @Test
    void la_documentation_de_l_api_est_generee() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/clients']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/vehicules/{id}/panne']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/contrats/{id}/restitution']").exists());
    }
}
