package fr.bfb.location.domain.vehicule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.domain.commun.DonneeInvalideException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ImmatriculationTest {

    @ParameterizedTest
    @ValueSource(strings = {"AB-123-CD", "ab123cd", "AB 123 CD", " ab-123-cd "})
    void une_plaque_francaise_est_toujours_reecrite_avec_ses_tirets(String saisie) {
        assertThat(new Immatriculation(saisie).valeur()).isEqualTo("AB-123-CD");
    }

    @Test
    void une_ancienne_plaque_ou_une_plaque_etrangere_est_acceptee_sans_separateurs() {
        assertThat(new Immatriculation("1234 ab 75").valeur()).isEqualTo("1234AB75");
    }

    @Test
    void deux_saisies_de_la_meme_plaque_sont_egales() {
        assertThat(new Immatriculation("ab123cd")).isEqualTo(new Immatriculation("AB-123-CD"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "A", "AB-123-CD-EF-456-GH", "AB*123"})
    void une_plaque_vide_trop_courte_trop_longue_ou_avec_des_symboles_est_refusee(String saisie) {
        assertThatThrownBy(() -> new Immatriculation(saisie)).isInstanceOf(DonneeInvalideException.class);
    }
}
