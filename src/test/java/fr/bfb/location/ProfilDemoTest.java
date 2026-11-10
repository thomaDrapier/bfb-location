package fr.bfb.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import fr.bfb.location.application.port.entree.ClientUseCases;
import fr.bfb.location.application.port.entree.ContratUseCases;
import fr.bfb.location.application.port.entree.VehiculeUseCases;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.contrat.FiltreContrats;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Le profil de démonstration (celui de la soutenance) démarre avec son jeu de données et son horloge réglable. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class ProfilDemoTest {

    @Autowired
    private ClientUseCases clients;
    @Autowired
    private VehiculeUseCases vehicules;
    @Autowired
    private ContratUseCases contrats;
    @Autowired
    private MockMvc mvc;

    @Test
    void le_jeu_de_donnees_de_demonstration_est_charge() {
        assertThat(clients.lister()).hasSize(3);
        assertThat(vehicules.lister(null)).hasSize(4);
        assertThat(contrats.rechercher(FiltreContrats.aucun())).hasSize(4);
        // Le contrat qui commence aujourd'hui a démarré : sa voiture est en location.
        assertThat(contrats.rechercher(new FiltreContrats(EtatContrat.EN_COURS, null, null))).hasSize(1);
        assertThat(vehicules.lister(EtatVehicule.EN_LOCATION)).hasSize(1);
    }

    @Test
    void l_horloge_de_demonstration_est_disponible() throws Exception {
        mvc.perform(get("/api/v1/demo/horloge"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imposee").value(false));
    }
}
