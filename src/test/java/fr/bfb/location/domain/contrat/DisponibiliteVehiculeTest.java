package fr.bfb.location.domain.contrat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.commun.ConflitException;
import fr.bfb.location.domain.commun.RegleMetierException;
import fr.bfb.location.domain.vehicule.Immatriculation;
import fr.bfb.location.domain.vehicule.Motorisation;
import fr.bfb.location.domain.vehicule.Vehicule;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Les deux règles centrales du sujet, vérifiées sans base de données. */
class DisponibiliteVehiculeTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 12, 1);

    private final Vehicule clio = Vehicule.creer("Renault", "Clio", Motorisation.ESSENCE, "Bleu",
            new Immatriculation("AB-123-CD"), LocalDate.of(2023, 6, 15), AUJOURDHUI);

    private static Periode periode(int debut, int fin) {
        return new Periode(LocalDate.of(2026, 12, debut), LocalDate.of(2026, 12, fin));
    }

    private Contrat contrat(int debut, int fin) {
        return Contrat.creer(ClientId.generer(), clio.id(), periode(debut, fin), AUJOURDHUI);
    }

    @Test
    void un_vehicule_sans_contrat_est_louable() {
        assertThatCode(() -> DisponibiliteVehicule.verifier(clio, periode(10, 15), List.of(), AUJOURDHUI))
                .doesNotThrowAnyException();
        assertThat(DisponibiliteVehicule.estLouable(clio, periode(10, 15), List.of(), AUJOURDHUI)).isTrue();
    }

    @Test
    void un_vehicule_en_panne_ne_peut_pas_etre_loue() {
        clio.declarerEnPanne();

        assertThatThrownBy(() -> DisponibiliteVehicule.verifier(clio, periode(10, 15), List.of(), AUJOURDHUI))
                .isInstanceOf(RegleMetierException.class)
                .extracting("code").isEqualTo("VEHICULE_EN_PANNE");
        assertThat(DisponibiliteVehicule.estLouable(clio, periode(10, 15), List.of(), AUJOURDHUI)).isFalse();
    }

    @Test
    void un_vehicule_ne_peut_pas_etre_loue_deux_fois_sur_des_periodes_qui_se_chevauchent() {
        List<Contrat> existants = List.of(contrat(10, 15));

        assertThatThrownBy(() -> DisponibiliteVehicule.verifier(clio, periode(14, 20), existants, AUJOURDHUI))
                .isInstanceOf(ConflitException.class)
                .extracting("code").isEqualTo("VEHICULE_DEJA_LOUE");
        assertThat(DisponibiliteVehicule.estLouable(clio, periode(14, 20), existants, AUJOURDHUI)).isFalse();
    }

    @Test
    void un_vehicule_peut_etre_loue_juste_apres_un_autre_contrat() {
        List<Contrat> existants = List.of(contrat(10, 15));

        assertThatCode(() -> DisponibiliteVehicule.verifier(clio, periode(16, 20), existants, AUJOURDHUI))
                .doesNotThrowAnyException();
    }

    @Test
    void un_contrat_annule_libere_la_periode() {
        Contrat annule = contrat(10, 15);
        annule.annuler("Changement de programme");

        assertThatCode(() -> DisponibiliteVehicule.verifier(clio, periode(10, 15), List.of(annule), AUJOURDHUI))
                .doesNotThrowAnyException();
    }

    @Test
    void un_vehicule_peut_etre_reserve_entre_deux_contrats() {
        List<Contrat> existants = List.of(contrat(5, 9), contrat(15, 20));

        assertThat(DisponibiliteVehicule.estLouable(clio, periode(10, 14), existants, AUJOURDHUI)).isTrue();
        assertThat(DisponibiliteVehicule.estLouable(clio, periode(9, 14), existants, AUJOURDHUI)).isFalse();
        assertThat(DisponibiliteVehicule.estLouable(clio, periode(10, 15), existants, AUJOURDHUI)).isFalse();
    }
}
