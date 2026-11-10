package fr.bfb.location.domain.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.domain.commun.DonneeInvalideException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NumeroPermisTest {

    @ParameterizedTest
    @ValueSource(strings = {"12AB34567", "12 ab 34567", "12-AB-34567", " 12.ab.34567 "})
    void les_differentes_saisies_d_un_meme_permis_donnent_le_meme_numero(String saisie) {
        assertThat(new NumeroPermis(saisie)).isEqualTo(new NumeroPermis("12AB34567"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "1234", "12AB!4567", "123456789012345678901"})
    void un_numero_vide_trop_court_trop_long_ou_avec_des_symboles_est_refuse(String saisie) {
        assertThatThrownBy(() -> new NumeroPermis(saisie)).isInstanceOf(DonneeInvalideException.class);
    }

    @Test
    void un_numero_absent_est_refuse() {
        assertThatThrownBy(() -> new NumeroPermis(null)).isInstanceOf(DonneeInvalideException.class);
    }
}
