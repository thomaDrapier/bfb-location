package fr.bfb.location.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import fr.bfb.location.application.port.entree.ActualisationContratsUseCase.Rapport;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Vehicule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * « Le temps qui passe » : grâce au port Horloge, on simule des jours entiers en une ligne
 * ({@code s.horloge.avancerDe(3)}) au lieu d'attendre réellement.
 */
class ActualisationContratsServiceTest {

    private final Scenario s = new Scenario();
    private Client marie;
    private Client karim;
    private Vehicule clio;

    @BeforeEach
    void preparer() {
        marie = s.clients.creer(Scenario.marie());
        karim = s.clients.creer(Scenario.karim());
        clio = s.vehicules.creer(Scenario.clio());
    }

    @Test
    void rien_ne_change_tant_qu_aucune_date_n_est_atteinte() {
        Contrat contrat = s.louer(marie, clio, 5, 8);
        s.horloge.avancerDe(4);

        Rapport rapport = s.actualisation.actualiser();

        assertThat(rapport.aChangeQuelqueChose()).isFalse();
        assertThat(s.etatDe(contrat)).isEqualTo(EtatContrat.EN_ATTENTE);
    }

    @Test
    void un_contrat_en_attente_demarre_le_jour_de_sa_date_de_debut() {
        Contrat contrat = s.louer(marie, clio, 5, 8);
        s.horloge.avancerDe(5);

        Rapport rapport = s.actualisation.actualiser();

        assertThat(rapport.date()).isEqualTo(Scenario.jour(5));
        assertThat(rapport.demarres()).extracting(Contrat::id).containsExactly(contrat.id());
        assertThat(s.etatDe(contrat)).isEqualTo(EtatContrat.EN_COURS);
        assertThat(s.etatDe(clio)).isEqualTo(EtatVehicule.EN_LOCATION);
    }

    // Règle : « si un client ne ramène pas le véhicule avant la date de fin du contrat,
    // le contrat doit passer au statut en retard ».
    @Test
    void un_contrat_non_restitue_passe_en_retard_le_lendemain_de_sa_date_de_fin() {
        Contrat contrat = s.louer(marie, clio, 0, 3);

        s.horloge.avancerDe(3); // dernier jour prévu : pas encore en retard
        assertThat(s.actualisation.actualiser().passesEnRetard()).isEmpty();
        assertThat(s.etatDe(contrat)).isEqualTo(EtatContrat.EN_COURS);

        s.horloge.avancerDe(1); // lendemain : en retard
        Rapport rapport = s.actualisation.actualiser();

        assertThat(rapport.passesEnRetard()).extracting(Contrat::id).containsExactly(contrat.id());
        assertThat(s.etatDe(contrat)).isEqualTo(EtatContrat.EN_RETARD);
        assertThat(s.etatDe(clio)).isEqualTo(EtatVehicule.EN_LOCATION);
    }

    @Test
    void un_contrat_restitue_a_temps_ne_passe_jamais_en_retard() {
        Contrat contrat = s.louer(marie, clio, 0, 3);
        s.horloge.avancerDe(3);
        s.contrats.restituer(contrat.id());
        s.horloge.avancerDe(5);

        Rapport rapport = s.actualisation.actualiser();

        assertThat(rapport.passesEnRetard()).isEmpty();
        assertThat(s.etatDe(contrat)).isEqualTo(EtatContrat.TERMINE);
    }

    // Règle : « si ce retard s'éternise et empêche le démarrage du contrat suivant,
    // celui-ci doit passer au statut annulé ».
    @Test
    void un_retard_qui_empeche_le_contrat_suivant_de_demarrer_l_annule() {
        Contrat deMarie = s.louer(marie, clio, 0, 3);
        Contrat deKarim = s.louer(karim, clio, 6, 9);

        // J+4 et J+5 : Marie est en retard, mais le contrat de Karim n'a pas encore commencé : il reste en attente.
        s.horloge.avancerDe(5);
        s.actualisation.actualiser();
        assertThat(s.etatDe(deMarie)).isEqualTo(EtatContrat.EN_RETARD);
        assertThat(s.etatDe(deKarim)).isEqualTo(EtatContrat.EN_ATTENTE);

        // J+6 : le contrat de Karim devrait démarrer, mais la Clio n'est pas revenue.
        s.horloge.avancerDe(1);
        Rapport rapport = s.actualisation.actualiser();

        assertThat(rapport.annules()).extracting(Contrat::id).containsExactly(deKarim.id());
        Contrat annule = s.contrats.trouver(deKarim.id());
        assertThat(annule.etat()).isEqualTo(EtatContrat.ANNULE);
        assertThat(annule.motifCloture()).isEqualTo(ActualisationContratsService.MOTIF_VEHICULE_NON_RESTITUE);
        assertThat(s.etatDe(deMarie)).isEqualTo(EtatContrat.EN_RETARD);
    }

    @Test
    void un_retard_resorbe_a_temps_n_annule_pas_le_contrat_suivant() {
        Contrat deMarie = s.louer(marie, clio, 0, 3);
        Contrat deKarim = s.louer(karim, clio, 6, 9);

        s.horloge.avancerDe(5);
        s.actualisation.actualiser();              // Marie est en retard…
        s.contrats.restituer(deMarie.id());        // … mais elle rend la Clio à J+5.

        s.horloge.avancerDe(1);
        Rapport rapport = s.actualisation.actualiser();

        assertThat(rapport.annules()).isEmpty();
        assertThat(rapport.demarres()).extracting(Contrat::id).containsExactly(deKarim.id());
        assertThat(s.etatDe(deKarim)).isEqualTo(EtatContrat.EN_COURS);
    }

    @Test
    void le_jour_meme_ou_le_premier_contrat_devient_en_retard_le_suivant_est_annule() {
        Contrat deMarie = s.louer(marie, clio, 0, 3);
        Contrat deKarim = s.louer(karim, clio, 4, 7);   // enchaîne dès le lendemain

        s.horloge.avancerDe(4);
        Rapport rapport = s.actualisation.actualiser();

        assertThat(rapport.passesEnRetard()).extracting(Contrat::id).containsExactly(deMarie.id());
        assertThat(rapport.annules()).extracting(Contrat::id).containsExactly(deKarim.id());
    }

    @Test
    void relancer_le_traitement_le_meme_jour_ne_change_rien_de_plus() {
        s.louer(marie, clio, 0, 3);
        s.louer(karim, clio, 4, 7);
        s.horloge.avancerDe(4);
        s.actualisation.actualiser();

        Rapport secondPassage = s.actualisation.actualiser();

        assertThat(secondPassage.aChangeQuelqueChose()).isFalse();
    }

    @Test
    void apres_plusieurs_jours_d_arret_le_traitement_rattrape_tout_en_un_seul_passage() {
        // L'application est « arrêtée » pendant 12 jours : aucun passage quotidien.
        Contrat premier = s.louer(marie, clio, 2, 4);
        Contrat second = s.louer(karim, clio, 6, 8);
        s.horloge.avancerDe(12);

        Rapport rapport = s.actualisation.actualiser();

        // Le premier contrat démarre (le véhicule était au parc), puis est aussitôt constaté en retard ;
        // le second ne peut donc pas démarrer : il est annulé.
        assertThat(rapport.demarres()).extracting(Contrat::id).containsExactly(premier.id());
        assertThat(rapport.passesEnRetard()).extracting(Contrat::id).containsExactly(premier.id());
        assertThat(rapport.annules()).extracting(Contrat::id).containsExactly(second.id());
        assertThat(s.etatDe(premier)).isEqualTo(EtatContrat.EN_RETARD);
        assertThat(s.etatDe(second)).isEqualTo(EtatContrat.ANNULE);
    }

    @Test
    void les_contrats_de_vehicules_differents_sont_traites_independamment() {
        Vehicule peugeot = s.vehicules.creer(Scenario.peugeot());
        Contrat surLaClio = s.louer(marie, clio, 0, 3);
        Contrat surLaPeugeot = s.louer(karim, peugeot, 4, 7);
        s.horloge.avancerDe(4);

        s.actualisation.actualiser();

        // Le retard de Marie sur la Clio ne gêne pas Karim, qui a réservé la Peugeot.
        assertThat(s.etatDe(surLaClio)).isEqualTo(EtatContrat.EN_RETARD);
        assertThat(s.etatDe(surLaPeugeot)).isEqualTo(EtatContrat.EN_COURS);
    }
}
