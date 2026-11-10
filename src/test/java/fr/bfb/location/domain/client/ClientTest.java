package fr.bfb.location.domain.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.domain.commun.DonneeInvalideException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Tests unitaires du domaine : du Java pur, sans Spring ni base de données (quelques millisecondes). */
class ClientTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 10);
    private static final Adresse ADRESSE = new Adresse("12 rue de la Paix", "75002", "Paris", "France");
    private static final NumeroPermis PERMIS = new NumeroPermis("12AB34567");

    @Test
    void un_client_valide_est_cree_avec_un_identifiant() {
        Client client = Client.creer("Dupont", "Marie", LocalDate.of(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI);

        assertThat(client.id()).isNotNull();
        assertThat(client.nom()).isEqualTo("Dupont");
        assertThat(client.prenom()).isEqualTo("Marie");
        assertThat(client.numeroPermis().valeur()).isEqualTo("12AB34567");
        assertThat(client.adresse().ville()).isEqualTo("Paris");
    }

    @Test
    void les_espaces_superflus_sont_retires_du_nom_et_du_prenom() {
        Client client = Client.creer("  Dupont   Martin ", " Marie ", LocalDate.of(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI);

        assertThat(client.nom()).isEqualTo("Dupont Martin");
        assertThat(client.prenom()).isEqualTo("Marie");
    }

    @Test
    void l_identite_est_comparee_sans_tenir_compte_de_la_casse_des_accents_ni_des_tirets() {
        Client a = Client.creer("DUPONT-MARTIN", "Hélène", LocalDate.of(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI);
        Client b = Client.creer("dupont martin", "helene", LocalDate.of(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI);

        assertThat(a.nomNormalise()).isEqualTo(b.nomNormalise()).isEqualTo("dupont martin");
        assertThat(a.prenomNormalise()).isEqualTo(b.prenomNormalise()).isEqualTo("helene");
    }

    @Test
    void un_nom_vide_est_refuse() {
        assertThatThrownBy(() -> Client.creer("  ", "Marie", LocalDate.of(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI))
                .isInstanceOf(DonneeInvalideException.class)
                .hasMessageContaining("Le nom est obligatoire");
    }

    @Test
    void une_date_de_naissance_dans_le_futur_est_refusee() {
        assertThatThrownBy(() -> Client.creer("Dupont", "Marie", AUJOURDHUI.plusDays(1), PERMIS, ADRESSE, AUJOURDHUI))
                .isInstanceOf(DonneeInvalideException.class)
                .hasMessageContaining("futur");
    }

    @Test
    void un_client_mineur_est_refuse() {
        LocalDate dixSeptAnsEtOnzeMois = AUJOURDHUI.minusYears(18).plusDays(1);

        assertThatThrownBy(() -> Client.creer("Dupont", "Léo", dixSeptAnsEtOnzeMois, PERMIS, ADRESSE, AUJOURDHUI))
                .isInstanceOf(DonneeInvalideException.class)
                .hasMessageContaining("18 ans");
    }

    @Test
    void un_client_est_accepte_le_jour_de_ses_18_ans() {
        Client client = Client.creer("Dupont", "Léo", AUJOURDHUI.minusYears(18), PERMIS, ADRESSE, AUJOURDHUI);

        assertThat(client.dateNaissance()).isEqualTo(AUJOURDHUI.minusYears(18));
    }

    @Test
    void une_modification_invalide_ne_change_rien_au_client() {
        Client client = Client.creer("Dupont", "Marie", LocalDate.of(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI);

        assertThatThrownBy(() -> client.modifier("Durand", "", LocalDate.of(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI))
                .isInstanceOf(DonneeInvalideException.class);

        // Le nom n'a pas été modifié alors qu'il était valide : la modification est « tout ou rien ».
        assertThat(client.nom()).isEqualTo("Dupont");
    }

    @Test
    void l_adresse_prend_la_france_comme_pays_par_defaut() {
        assertThat(new Adresse("1 rue A", "69001", "Lyon", null).pays()).isEqualTo("France");
    }

    @Test
    void une_adresse_sans_ville_est_refusee() {
        assertThatThrownBy(() -> new Adresse("1 rue A", "69001", " ", "France"))
                .isInstanceOf(DonneeInvalideException.class)
                .hasMessageContaining("La ville");
    }
}
