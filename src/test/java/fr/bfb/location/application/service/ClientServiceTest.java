package fr.bfb.location.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.application.port.entree.DonneesClient;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.commun.ConflitException;
import fr.bfb.location.domain.commun.IntrouvableException;
import fr.bfb.location.domain.commun.RegleMetierException;
import fr.bfb.location.domain.vehicule.Vehicule;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ClientServiceTest {

    private final Scenario s = new Scenario();

    @Test
    void un_client_cree_est_retrouve_par_son_identifiant() {
        Client marie = s.clients.creer(Scenario.marie());

        assertThat(s.clients.trouver(marie.id()).nom()).isEqualTo("Dupont");
        assertThat(s.clients.lister()).hasSize(1);
    }

    // Règle : « un client doit être unique (par son nom, son prénom et sa date de naissance) ».
    @Test
    void deux_clients_de_meme_nom_prenom_et_date_de_naissance_sont_refuses() {
        s.clients.creer(Scenario.marie());
        DonneesClient homonyme = new DonneesClient("DUPONT", "marie", LocalDate.of(1990, 4, 12), "99ZZ99999",
                "1 rue Ailleurs", "13001", "Marseille", "France");

        assertThatThrownBy(() -> s.clients.creer(homonyme))
                .isInstanceOf(ConflitException.class)
                .extracting("code").isEqualTo("CLIENT_DEJA_EXISTANT");
        assertThat(s.clients.lister()).hasSize(1);
    }

    @Test
    void un_homonyme_ne_a_une_autre_date_est_accepte() {
        s.clients.creer(Scenario.marie());
        DonneesClient homonyme = new DonneesClient("Dupont", "Marie", LocalDate.of(1991, 4, 12), "99ZZ99999",
                "1 rue Ailleurs", "13001", "Marseille", "France");

        assertThatCode(() -> s.clients.creer(homonyme)).doesNotThrowAnyException();
        assertThat(s.clients.lister()).hasSize(2);
    }

    // Règle : « deux clients distincts ne peuvent pas avoir le même numéro de permis ».
    @Test
    void deux_clients_ne_peuvent_pas_avoir_le_meme_numero_de_permis() {
        s.clients.creer(Scenario.marie());
        DonneesClient autre = new DonneesClient("Durand", "Paul", LocalDate.of(1980, 1, 1), "12 ab 34567",
                "1 rue Ailleurs", "13001", "Marseille", "France");

        assertThatThrownBy(() -> s.clients.creer(autre))
                .isInstanceOf(ConflitException.class)
                .extracting("code").isEqualTo("PERMIS_DEJA_ATTRIBUE");
    }

    @Test
    void un_client_peut_etre_modifie_sans_entrer_en_conflit_avec_lui_meme() {
        Client marie = s.clients.creer(Scenario.marie());
        DonneesClient demenagement = new DonneesClient("Dupont", "Marie", LocalDate.of(1990, 4, 12), "12AB34567",
                "8 cours Mirabeau", "13100", "Aix-en-Provence", "France");

        Client modifie = s.clients.modifier(marie.id(), demenagement);

        assertThat(modifie.adresse().ville()).isEqualTo("Aix-en-Provence");
        assertThat(s.clients.trouver(marie.id()).adresse().ville()).isEqualTo("Aix-en-Provence");
    }

    @Test
    void une_modification_ne_peut_pas_creer_de_doublon() {
        s.clients.creer(Scenario.marie());
        Client karim = s.clients.creer(Scenario.karim());
        DonneesClient usurpation = new DonneesClient("Benali", "Karim", LocalDate.of(1985, 11, 3), "12AB34567",
                "5 avenue Jean Jaurès", "69007", "Lyon", "France");

        assertThatThrownBy(() -> s.clients.modifier(karim.id(), usurpation))
                .isInstanceOf(ConflitException.class)
                .extracting("code").isEqualTo("PERMIS_DEJA_ATTRIBUE");
        // L'ancien numéro de permis est conservé.
        assertThat(s.clients.trouver(karim.id()).numeroPermis().valeur()).isEqualTo("98ZX76543");
    }

    @Test
    void un_client_inconnu_est_signale() {
        assertThatThrownBy(() -> s.clients.trouver(ClientId.generer()))
                .isInstanceOf(IntrouvableException.class)
                .extracting("code").isEqualTo("CLIENT_INTROUVABLE");
    }

    @Test
    void un_client_sans_contrat_peut_etre_supprime() {
        Client marie = s.clients.creer(Scenario.marie());

        s.clients.supprimer(marie.id());

        assertThat(s.clients.lister()).isEmpty();
    }

    @Test
    void un_client_qui_a_des_contrats_ne_peut_pas_etre_supprime() {
        Client marie = s.clients.creer(Scenario.marie());
        Vehicule clio = s.vehicules.creer(Scenario.clio());
        s.louer(marie, clio, 5, 8);

        assertThatThrownBy(() -> s.clients.supprimer(marie.id()))
                .isInstanceOf(RegleMetierException.class)
                .extracting("code").isEqualTo("CLIENT_AVEC_CONTRATS");
        assertThat(s.clients.lister()).hasSize(1);
    }
}
