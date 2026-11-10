package fr.bfb.location.domain.contrat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.domain.commun.DonneeInvalideException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PeriodeTest {

    private static Periode decembre(int debut, int fin) {
        return new Periode(LocalDate.of(2026, 12, debut), LocalDate.of(2026, 12, fin));
    }

    /** La période de référence va du 10 au 15 décembre ; on la compare à toutes les situations possibles. */
    @ParameterizedTest(name = "du {0} au {1} décembre : chevauchement = {2}")
    @CsvSource({
            " 1,  9, false",   // entièrement avant
            " 1, 10, true",    // se termine le jour où l'autre commence : un jour commun
            " 8, 12, true",    // à cheval sur le début
            "10, 15, true",    // identique
            "11, 14, true",    // à l'intérieur
            " 5, 20, true",    // englobante
            "13, 18, true",    // à cheval sur la fin
            "15, 20, true",    // commence le jour où l'autre se termine : un jour commun
            "16, 20, false",   // entièrement après
    })
    void chevauchement_avec_la_periode_du_10_au_15(int debut, int fin, boolean attendu) {
        Periode reference = decembre(10, 15);
        Periode autre = decembre(debut, fin);

        assertThat(reference.chevauche(autre)).isEqualTo(attendu);
        // Le chevauchement est symétrique.
        assertThat(autre.chevauche(reference)).isEqualTo(attendu);
    }

    @Test
    void une_periode_d_un_seul_jour_est_valide() {
        assertThat(decembre(10, 10).nombreDeJours()).isEqualTo(1);
    }

    @Test
    void la_duree_compte_les_deux_bornes() {
        assertThat(decembre(1, 3).nombreDeJours()).isEqualTo(3);
    }

    @Test
    void une_fin_avant_le_debut_est_refusee() {
        assertThatThrownBy(() -> decembre(15, 10))
                .isInstanceOf(DonneeInvalideException.class)
                .extracting("code").isEqualTo("PERIODE_INVALIDE");
    }

    @Test
    void les_dates_sont_obligatoires() {
        assertThatThrownBy(() -> new Periode(null, LocalDate.of(2026, 12, 1)))
                .isInstanceOf(DonneeInvalideException.class);
        assertThatThrownBy(() -> new Periode(LocalDate.of(2026, 12, 1), null))
                .isInstanceOf(DonneeInvalideException.class);
    }

    @Test
    void contient_inclut_les_deux_bornes() {
        Periode periode = decembre(10, 15);

        assertThat(periode.contient(LocalDate.of(2026, 12, 10))).isTrue();
        assertThat(periode.contient(LocalDate.of(2026, 12, 15))).isTrue();
        assertThat(periode.contient(LocalDate.of(2026, 12, 9))).isFalse();
        assertThat(periode.contient(LocalDate.of(2026, 12, 16))).isFalse();
    }
}
