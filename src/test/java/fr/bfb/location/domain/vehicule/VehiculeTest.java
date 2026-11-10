package fr.bfb.location.domain.vehicule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.domain.commun.DonneeInvalideException;
import fr.bfb.location.domain.commun.RegleMetierException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class VehiculeTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 10);

    private static Vehicule clio() {
        return Vehicule.creer("Renault", "Clio", Motorisation.ESSENCE, "Bleu",
                new Immatriculation("AB-123-CD"), LocalDate.of(2023, 6, 15), AUJOURDHUI);
    }

    @Test
    void un_nouveau_vehicule_est_disponible() {
        assertThat(clio().etat()).isEqualTo(EtatVehicule.DISPONIBLE);
    }

    @Test
    void une_date_d_acquisition_dans_le_futur_est_refusee() {
        assertThatThrownBy(() -> Vehicule.creer("Renault", "Clio", Motorisation.ESSENCE, "Bleu",
                new Immatriculation("AB-123-CD"), AUJOURDHUI.plusDays(1), AUJOURDHUI))
                .isInstanceOf(DonneeInvalideException.class)
                .hasMessageContaining("futur");
    }

    @Test
    void une_marque_vide_est_refusee() {
        assertThatThrownBy(() -> Vehicule.creer(" ", "Clio", Motorisation.ESSENCE, "Bleu",
                new Immatriculation("AB-123-CD"), AUJOURDHUI, AUJOURDHUI))
                .isInstanceOf(DonneeInvalideException.class)
                .hasMessageContaining("La marque");
    }

    @Test
    void un_vehicule_part_en_location_puis_revient_au_parc() {
        Vehicule vehicule = clio();

        vehicule.partirEnLocation();
        assertThat(vehicule.etat()).isEqualTo(EtatVehicule.EN_LOCATION);

        vehicule.revenirDeLocation();
        assertThat(vehicule.etat()).isEqualTo(EtatVehicule.DISPONIBLE);
    }

    @Test
    void un_vehicule_deja_en_location_ne_peut_pas_repartir() {
        Vehicule vehicule = clio();
        vehicule.partirEnLocation();

        assertThatThrownBy(vehicule::partirEnLocation)
                .isInstanceOf(RegleMetierException.class)
                .extracting("code").isEqualTo("VEHICULE_INDISPONIBLE");
    }

    @Test
    void un_vehicule_en_panne_ne_peut_pas_partir_en_location() {
        Vehicule vehicule = clio();
        vehicule.declarerEnPanne();

        assertThatThrownBy(vehicule::partirEnLocation).isInstanceOf(RegleMetierException.class);
    }

    @Test
    void une_panne_peut_etre_declaree_au_parc_comme_en_location() {
        Vehicule auParc = clio();
        auParc.declarerEnPanne();
        assertThat(auParc.estEnPanne()).isTrue();

        Vehicule enLocation = clio();
        enLocation.partirEnLocation();
        enLocation.declarerEnPanne();
        assertThat(enLocation.estEnPanne()).isTrue();
    }

    @Test
    void une_panne_ne_peut_pas_etre_declaree_deux_fois() {
        Vehicule vehicule = clio();
        vehicule.declarerEnPanne();

        assertThatThrownBy(vehicule::declarerEnPanne)
                .isInstanceOf(RegleMetierException.class)
                .extracting("code").isEqualTo("VEHICULE_DEJA_EN_PANNE");
    }

    @Test
    void un_vehicule_repare_redevient_disponible() {
        Vehicule vehicule = clio();
        vehicule.declarerEnPanne();

        vehicule.remettreEnService();

        assertThat(vehicule.estDisponible()).isTrue();
    }

    @Test
    void seul_un_vehicule_en_panne_peut_etre_remis_en_service() {
        assertThatThrownBy(() -> clio().remettreEnService())
                .isInstanceOf(RegleMetierException.class)
                .extracting("code").isEqualTo("VEHICULE_PAS_EN_PANNE");
    }

    @Test
    void seul_un_vehicule_en_location_peut_revenir_de_location() {
        assertThatThrownBy(() -> clio().revenirDeLocation())
                .isInstanceOf(RegleMetierException.class)
                .extracting("code").isEqualTo("VEHICULE_PAS_EN_LOCATION");
    }
}
