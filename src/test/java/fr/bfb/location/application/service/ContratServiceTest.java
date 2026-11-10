package fr.bfb.location.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.application.port.entree.DemandeDeLocation;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.commun.ConflitException;
import fr.bfb.location.domain.commun.DonneeInvalideException;
import fr.bfb.location.domain.commun.IntrouvableException;
import fr.bfb.location.domain.commun.RegleMetierException;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.contrat.FiltreContrats;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Vehicule;
import fr.bfb.location.domain.vehicule.VehiculeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ContratServiceTest {

    private final Scenario s = new Scenario();
    private Client marie;
    private Client karim;
    private Vehicule clio;
    private Vehicule peugeot;

    @BeforeEach
    void preparer() {
        marie = s.clients.creer(Scenario.marie());
        karim = s.clients.creer(Scenario.karim());
        clio = s.vehicules.creer(Scenario.clio());
        peugeot = s.vehicules.creer(Scenario.peugeot());
    }

    // ------------------------------------------------------------------ création

    @Test
    void une_reservation_future_cree_un_contrat_en_attente_et_laisse_le_vehicule_au_parc() {
        Contrat contrat = s.louer(marie, clio, 5, 8);

        assertThat(contrat.etat()).isEqualTo(EtatContrat.EN_ATTENTE);
        assertThat(contrat.clientId()).isEqualTo(marie.id());
        assertThat(contrat.vehiculeId()).isEqualTo(clio.id());
        assertThat(s.etatDe(clio)).isEqualTo(EtatVehicule.DISPONIBLE);
    }

    @Test
    void une_location_qui_commence_aujourd_hui_demarre_immediatement() {
        Contrat contrat = s.louer(marie, clio, 0, 3);

        assertThat(contrat.etat()).isEqualTo(EtatContrat.EN_COURS);
        assertThat(s.etatDe(contrat)).isEqualTo(EtatContrat.EN_COURS);
        assertThat(s.etatDe(clio)).isEqualTo(EtatVehicule.EN_LOCATION);
    }

    // Règle : « un véhicule ne peut être loué que par un seul client sur une période donnée ».
    @Test
    void un_vehicule_ne_peut_pas_etre_loue_par_deux_clients_sur_la_meme_periode() {
        s.louer(marie, clio, 5, 8);

        assertThatThrownBy(() -> s.louer(karim, clio, 8, 10))
                .isInstanceOf(ConflitException.class)
                .extracting("code").isEqualTo("VEHICULE_DEJA_LOUE");
        assertThat(s.contrats.rechercher(FiltreContrats.aucun())).hasSize(1);
    }

    @Test
    void un_vehicule_peut_etre_reserve_le_lendemain_de_la_fin_d_un_autre_contrat() {
        s.louer(marie, clio, 5, 8);

        Contrat suivant = s.louer(karim, clio, 9, 10);

        assertThat(suivant.etat()).isEqualTo(EtatContrat.EN_ATTENTE);
    }

    // Règle : « un client peut louer plusieurs véhicules sur la même période ».
    @Test
    void un_client_peut_louer_plusieurs_vehicules_sur_la_meme_periode() {
        s.louer(marie, clio, 5, 8);

        Contrat second = s.louer(marie, peugeot, 5, 8);

        assertThat(second.etat()).isEqualTo(EtatContrat.EN_ATTENTE);
        assertThat(s.contrats.rechercher(new FiltreContrats(null, marie.id(), null))).hasSize(2);
    }

    // Règle : « les véhicules réputés en panne ne peuvent pas être loués ».
    @Test
    void un_vehicule_en_panne_ne_peut_pas_etre_loue() {
        s.vehicules.declarerEnPanne(clio.id());

        assertThatThrownBy(() -> s.louer(marie, clio, 5, 8))
                .isInstanceOf(RegleMetierException.class)
                .extracting("code").isEqualTo("VEHICULE_EN_PANNE");
    }

    @Test
    void un_vehicule_repare_peut_de_nouveau_etre_loue() {
        s.vehicules.declarerEnPanne(clio.id());
        s.vehicules.remettreEnService(clio.id());

        assertThat(s.louer(marie, clio, 5, 8).etat()).isEqualTo(EtatContrat.EN_ATTENTE);
    }

    @Test
    void une_location_dans_le_passe_est_refusee() {
        assertThatThrownBy(() -> s.louer(marie, clio, -2, 3))
                .isInstanceOf(DonneeInvalideException.class)
                .extracting("code").isEqualTo("CONTRAT_DANS_LE_PASSE");
    }

    @Test
    void une_date_de_fin_anterieure_au_debut_est_refusee() {
        assertThatThrownBy(() -> s.louer(marie, clio, 8, 5))
                .isInstanceOf(DonneeInvalideException.class)
                .extracting("code").isEqualTo("PERIODE_INVALIDE");
    }

    @Test
    void un_client_ou_un_vehicule_inconnu_est_signale() {
        DemandeDeLocation clientInconnu =
                new DemandeDeLocation(ClientId.generer(), clio.id(), Scenario.jour(5), Scenario.jour(8));
        DemandeDeLocation vehiculeInconnu =
                new DemandeDeLocation(marie.id(), VehiculeId.generer(), Scenario.jour(5), Scenario.jour(8));

        assertThatThrownBy(() -> s.contrats.creer(clientInconnu))
                .isInstanceOf(IntrouvableException.class)
                .extracting("code").isEqualTo("CLIENT_INTROUVABLE");
        assertThatThrownBy(() -> s.contrats.creer(vehiculeInconnu))
                .isInstanceOf(IntrouvableException.class)
                .extracting("code").isEqualTo("VEHICULE_INTROUVABLE");
    }

    // ------------------------------------------------------------------ annulation

    @Test
    void annuler_un_contrat_en_attente_libere_la_periode() {
        Contrat contrat = s.louer(marie, clio, 5, 8);

        Contrat annule = s.contrats.annuler(contrat.id(), null);

        assertThat(annule.etat()).isEqualTo(EtatContrat.ANNULE);
        assertThat(annule.motifCloture()).isEqualTo(ContratService.MOTIF_ANNULATION_PAR_DEFAUT);
        // La période est de nouveau libre pour un autre client.
        assertThat(s.louer(karim, clio, 5, 8).etat()).isEqualTo(EtatContrat.EN_ATTENTE);
    }

    @Test
    void un_contrat_en_cours_ne_peut_pas_etre_annule() {
        Contrat enCours = s.louer(marie, clio, 0, 3);

        assertThatThrownBy(() -> s.contrats.annuler(enCours.id(), "trop tard"))
                .isInstanceOf(RegleMetierException.class)
                .extracting("code").isEqualTo("TRANSITION_CONTRAT_INTERDITE");
    }

    // ------------------------------------------------------------------ restitution

    @Test
    void la_restitution_termine_le_contrat_et_rend_le_vehicule_disponible() {
        Contrat contrat = s.louer(marie, clio, 0, 3);
        s.horloge.avancerDe(2);

        Contrat termine = s.contrats.restituer(contrat.id());

        assertThat(termine.etat()).isEqualTo(EtatContrat.TERMINE);
        assertThat(termine.dateRetourEffective()).isEqualTo(Scenario.jour(2));
        assertThat(s.etatDe(clio)).isEqualTo(EtatVehicule.DISPONIBLE);
    }

    @Test
    void un_vehicule_rendu_en_avance_peut_etre_reloue_des_le_lendemain() {
        Contrat contrat = s.louer(marie, clio, 0, 10);
        s.horloge.avancerDe(2);
        s.contrats.restituer(contrat.id());

        // Le contrat de Marie courait jusqu'à J+10, mais le véhicule est revenu à J+2.
        Contrat suivant = s.contrats.creer(
                new DemandeDeLocation(karim.id(), clio.id(), Scenario.jour(3), Scenario.jour(6)));

        assertThat(suivant.etat()).isEqualTo(EtatContrat.EN_ATTENTE);
    }

    @Test
    void on_ne_peut_pas_restituer_un_vehicule_qui_n_est_pas_encore_parti() {
        Contrat enAttente = s.louer(marie, clio, 5, 8);

        assertThatThrownBy(() -> s.contrats.restituer(enAttente.id()))
                .isInstanceOf(RegleMetierException.class);
        assertThat(s.etatDe(enAttente)).isEqualTo(EtatContrat.EN_ATTENTE);
    }

    // ------------------------------------------------------------------ recherche

    @Test
    void les_contrats_se_filtrent_par_etat_client_et_vehicule() {
        Contrat enCours = s.louer(marie, clio, 0, 3);
        Contrat enAttente = s.louer(karim, peugeot, 5, 8);

        assertThat(s.contrats.rechercher(new FiltreContrats(EtatContrat.EN_COURS, null, null)))
                .extracting(Contrat::id).containsExactly(enCours.id());
        assertThat(s.contrats.rechercher(new FiltreContrats(null, karim.id(), null)))
                .extracting(Contrat::id).containsExactly(enAttente.id());
        assertThat(s.contrats.rechercher(new FiltreContrats(null, null, clio.id())))
                .extracting(Contrat::id).containsExactly(enCours.id());
        assertThat(s.contrats.rechercher(new FiltreContrats(EtatContrat.ANNULE, marie.id(), clio.id()))).isEmpty();
    }
}
