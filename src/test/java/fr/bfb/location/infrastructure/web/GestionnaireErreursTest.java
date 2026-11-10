package fr.bfb.location.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import fr.bfb.location.domain.commun.ConflitException;
import fr.bfb.location.domain.commun.DonneeInvalideException;
import fr.bfb.location.domain.commun.IntrouvableException;
import fr.bfb.location.domain.commun.RegleMetierException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ProblemDetail;

/** La table de correspondance entre les erreurs et les codes HTTP, vérifiée sans démarrer Spring. */
class GestionnaireErreursTest {

    private final GestionnaireErreurs gestionnaire = new GestionnaireErreurs();

    @Test
    void chaque_famille_d_erreur_metier_a_son_code_http() {
        assertThat(gestionnaire.erreurMetier(new DonneeInvalideException("x")).getStatus()).isEqualTo(400);
        assertThat(gestionnaire.erreurMetier(new IntrouvableException("C", "x")).getStatus()).isEqualTo(404);
        assertThat(gestionnaire.erreurMetier(new ConflitException("C", "x")).getStatus()).isEqualTo(409);
        assertThat(gestionnaire.erreurMetier(new RegleMetierException("C", "x")).getStatus()).isEqualTo(422);
    }

    @Test
    void le_code_et_le_message_de_l_erreur_metier_sont_transmis() {
        ProblemDetail probleme = gestionnaire.erreurMetier(
                new RegleMetierException("VEHICULE_EN_PANNE", "Le véhicule est en panne."));

        assertThat(probleme.getDetail()).isEqualTo("Le véhicule est en panne.");
        assertThat(probleme.getProperties()).containsEntry("code", "VEHICULE_EN_PANNE");
    }

    @Test
    void une_contrainte_de_la_base_violee_donne_un_conflit() {
        ProblemDetail probleme = gestionnaire.contrainteViolee(new DataIntegrityViolationException("doublon"));

        assertThat(probleme.getStatus()).isEqualTo(409);
        assertThat(probleme.getProperties()).containsEntry("code", "CONFLIT_DE_DONNEES");
    }

    @Test
    void une_modification_concurrente_donne_un_conflit_a_rejouer() {
        ProblemDetail probleme = gestionnaire.modificationConcurrente(
                new OptimisticLockingFailureException("version périmée"));

        assertThat(probleme.getStatus()).isEqualTo(409);
        assertThat(probleme.getProperties()).containsEntry("code", "MODIFICATION_CONCURRENTE");
    }

    @Test
    void une_erreur_inattendue_ne_laisse_fuir_aucun_detail_technique() {
        ProblemDetail probleme = gestionnaire.erreurInattendue(
                new IllegalStateException("NullPointer dans fr.bfb.location.Secret, mot de passe = 1234"));

        assertThat(probleme.getStatus()).isEqualTo(500);
        assertThat(probleme.getProperties()).containsEntry("code", "ERREUR_INTERNE");
        assertThat(probleme.getDetail()).doesNotContain("Secret", "1234", "NullPointer");
    }
}
