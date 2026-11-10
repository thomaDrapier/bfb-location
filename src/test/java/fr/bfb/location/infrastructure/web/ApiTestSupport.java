package fr.bfb.location.infrastructure.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import fr.bfb.location.infrastructure.horloge.HorlogeReglable;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Socle des tests d'intégration de l'API.
 *
 * <p>Ici, tout est réel : Spring démarre l'application complète, les requêtes HTTP traversent
 * les contrôleurs, les cas d'usage, JPA et une vraie base SQL (H2 en mémoire, créée par Flyway).
 * Seul le réseau est simulé (MockMvc). Chaque test repart d'une base vide, au 1er décembre 2026.</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class ApiTestSupport {

    protected static final LocalDate JOUR_J = LocalDate.of(2026, 12, 1);

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected HorlogeReglable horloge;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void repartirDeZero() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("DELETE FROM contrat");
        jdbc.update("DELETE FROM vehicule");
        jdbc.update("DELETE FROM client");
        horloge.reglerSur(JOUR_J);
    }

    /** Jour J + n jours, au format attendu par l'API (AAAA-MM-JJ). */
    protected static String jour(int n) {
        return JOUR_J.plusDays(n).toString();
    }

    protected static String jsonClient(String nom, String prenom, String dateNaissance, String numeroPermis) {
        return """
                {
                  "nom": "%s",
                  "prenom": "%s",
                  "dateNaissance": "%s",
                  "numeroPermis": "%s",
                  "adresse": { "rue": "12 rue de la Paix", "codePostal": "75002", "ville": "Paris" }
                }
                """.formatted(nom, prenom, dateNaissance, numeroPermis);
    }

    protected static String jsonVehicule(String marque, String modele, String immatriculation) {
        return """
                {
                  "marque": "%s",
                  "modele": "%s",
                  "motorisation": "ESSENCE",
                  "couleur": "Bleu",
                  "immatriculation": "%s",
                  "dateAcquisition": "2023-06-15"
                }
                """.formatted(marque, modele, immatriculation);
    }

    protected static String jsonContrat(String clientId, String vehiculeId, String dateDebut, String dateFin) {
        return """
                { "clientId": "%s", "vehiculeId": "%s", "dateDebut": "%s", "dateFin": "%s" }
                """.formatted(clientId, vehiculeId, dateDebut, dateFin);
    }

    protected ResultActions poster(String url, String json) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    protected ResultActions poster(String url) throws Exception {
        return mvc.perform(post(url));
    }

    /** Crée un client et renvoie son identifiant. */
    protected String creerClient(String nom, String prenom, String dateNaissance, String numeroPermis)
            throws Exception {
        return idDe(poster("/api/v1/clients", jsonClient(nom, prenom, dateNaissance, numeroPermis))
                .andExpect(status().isCreated()));
    }

    /** Crée un véhicule et renvoie son identifiant. */
    protected String creerVehicule(String marque, String modele, String immatriculation) throws Exception {
        return idDe(poster("/api/v1/vehicules", jsonVehicule(marque, modele, immatriculation))
                .andExpect(status().isCreated()));
    }

    /** Crée un contrat de J+debut à J+fin et renvoie son identifiant. */
    protected String creerContrat(String clientId, String vehiculeId, int debut, int fin) throws Exception {
        return idDe(poster("/api/v1/contrats", jsonContrat(clientId, vehiculeId, jour(debut), jour(fin)))
                .andExpect(status().isCreated()));
    }

    /** Règle l'horloge de démonstration sur J+n : l'API applique aussitôt les effets du temps qui passe. */
    protected ResultActions allerAuJour(int n) throws Exception {
        return mvc.perform(put("/api/v1/demo/horloge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"date\": \"" + jour(n) + "\" }"))
                .andExpect(status().isOk());
    }

    protected static String idDe(ResultActions reponse) throws Exception {
        String corps = reponse.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(corps, "$.id");
    }
}
