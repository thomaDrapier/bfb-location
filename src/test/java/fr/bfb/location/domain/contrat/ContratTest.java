package fr.bfb.location.domain.contrat;

import static fr.bfb.location.domain.contrat.EtatContrat.ANNULE;
import static fr.bfb.location.domain.contrat.EtatContrat.EN_ATTENTE;
import static fr.bfb.location.domain.contrat.EtatContrat.EN_COURS;
import static fr.bfb.location.domain.contrat.EtatContrat.EN_RETARD;
import static fr.bfb.location.domain.contrat.EtatContrat.TERMINE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.commun.DonneeInvalideException;
import fr.bfb.location.domain.commun.RegleMetierException;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ContratTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 12, 1);
    private static final ClientId CLIENT = ClientId.generer();
    private static final VehiculeId VEHICULE = VehiculeId.generer();

    /** Contrat du 10 au 15 décembre, créé le 1er. */
    private static Contrat contratDu10Au15() {
        return Contrat.creer(CLIENT, VEHICULE, periode(10, 15), AUJOURDHUI);
    }

    private static Periode periode(int debut, int fin) {
        return new Periode(LocalDate.of(2026, 12, debut), LocalDate.of(2026, 12, fin));
    }

    private static LocalDate le(int jour) {
        return LocalDate.of(2026, 12, jour);
    }

    /** Fabrique un contrat directement dans l'état voulu, comme s'il sortait de la base. */
    private static Contrat contratDansLEtat(EtatContrat etat) {
        return Contrat.reconstituer(ContratId.generer(), CLIENT, VEHICULE, periode(10, 15), etat, null, null);
    }

    // ------------------------------------------------------------------ création

    @Test
    void un_nouveau_contrat_est_en_attente() {
        Contrat contrat = contratDu10Au15();

        assertThat(contrat.etat()).isEqualTo(EN_ATTENTE);
        assertThat(contrat.id()).isNotNull();
        assertThat(contrat.dateRetourEffective()).isNull();
        assertThat(contrat.motifCloture()).isNull();
    }

    @Test
    void un_contrat_peut_commencer_aujourd_hui() {
        Contrat contrat = Contrat.creer(CLIENT, VEHICULE, new Periode(AUJOURDHUI, AUJOURDHUI.plusDays(2)), AUJOURDHUI);

        assertThat(contrat.doitDemarrerAu(AUJOURDHUI)).isTrue();
    }

    @Test
    void un_contrat_ne_peut_pas_commencer_dans_le_passe() {
        Periode hier = new Periode(AUJOURDHUI.minusDays(1), AUJOURDHUI.plusDays(2));

        assertThatThrownBy(() -> Contrat.creer(CLIENT, VEHICULE, hier, AUJOURDHUI))
                .isInstanceOf(DonneeInvalideException.class)
                .extracting("code").isEqualTo("CONTRAT_DANS_LE_PASSE");
    }

    // ------------------------------------------------------------------ machine à états

    /** La table de vérité complète : pour chaque état de départ, les seuls états d'arrivée autorisés. */
    private static final Map<EtatContrat, Set<EtatContrat>> TRANSITIONS_AUTORISEES = Map.of(
            EN_ATTENTE, Set.of(EN_COURS, ANNULE),
            EN_COURS, Set.of(EN_RETARD, TERMINE),
            EN_RETARD, Set.of(TERMINE),
            TERMINE, Set.of(),
            ANNULE, Set.of());

    @ParameterizedTest
    @EnumSource(EtatContrat.class)
    void seules_les_transitions_prevues_sont_autorisees(EtatContrat depart) {
        for (EtatContrat arrivee : EtatContrat.values()) {
            boolean attendu = TRANSITIONS_AUTORISEES.get(depart).contains(arrivee);
            assertThat(depart.peutPasserA(arrivee))
                    .as("%s -> %s", depart, arrivee)
                    .isEqualTo(attendu);
        }
    }

    @Test
    void deroulement_normal_en_attente_puis_en_cours_puis_termine() {
        Contrat contrat = contratDu10Au15();

        contrat.demarrer();
        assertThat(contrat.etat()).isEqualTo(EN_COURS);

        contrat.terminer(le(15), null);
        assertThat(contrat.etat()).isEqualTo(TERMINE);
        assertThat(contrat.dateRetourEffective()).isEqualTo(le(15));
    }

    @Test
    void deroulement_avec_retard_en_cours_puis_en_retard_puis_termine() {
        Contrat contrat = contratDu10Au15();
        contrat.demarrer();

        contrat.marquerEnRetard();
        assertThat(contrat.etat()).isEqualTo(EN_RETARD);

        contrat.terminer(le(18), null);
        assertThat(contrat.etat()).isEqualTo(TERMINE);
        assertThat(contrat.dateRetourEffective()).isEqualTo(le(18));
    }

    @Test
    void un_contrat_en_attente_peut_etre_annule_avec_un_motif() {
        Contrat contrat = contratDu10Au15();

        contrat.annuler("  Changement de programme  ");

        assertThat(contrat.etat()).isEqualTo(ANNULE);
        assertThat(contrat.motifCloture()).isEqualTo("Changement de programme");
    }

    @ParameterizedTest
    @EnumSource(value = EtatContrat.class, names = {"EN_COURS", "EN_RETARD", "TERMINE", "ANNULE"})
    void un_contrat_deja_demarre_ou_clos_ne_peut_plus_etre_annule(EtatContrat etat) {
        Contrat contrat = contratDansLEtat(etat);

        assertThatThrownBy(() -> contrat.annuler("trop tard"))
                .isInstanceOf(RegleMetierException.class)
                .extracting("code").isEqualTo("TRANSITION_CONTRAT_INTERDITE");
        assertThat(contrat.etat()).isEqualTo(etat);
    }

    @ParameterizedTest
    @EnumSource(value = EtatContrat.class, names = {"EN_ATTENTE", "TERMINE", "ANNULE"})
    void on_ne_peut_restituer_qu_un_vehicule_reellement_parti(EtatContrat etat) {
        Contrat contrat = contratDansLEtat(etat);

        assertThatThrownBy(() -> contrat.terminer(le(12), null)).isInstanceOf(RegleMetierException.class);
        assertThat(contrat.dateRetourEffective()).isNull();
    }

    // ------------------------------------------------------------------ le temps qui passe

    @Test
    void un_contrat_en_attente_doit_demarrer_a_partir_de_sa_date_de_debut() {
        Contrat contrat = contratDu10Au15();

        assertThat(contrat.doitDemarrerAu(le(9))).isFalse();
        assertThat(contrat.doitDemarrerAu(le(10))).isTrue();
        assertThat(contrat.doitDemarrerAu(le(11))).isTrue();
    }

    @Test
    void un_contrat_en_cours_est_en_retard_a_partir_du_lendemain_de_sa_date_de_fin() {
        Contrat contrat = contratDu10Au15();
        contrat.demarrer();

        // Le 15, dernier jour prévu, le client est encore dans les temps.
        assertThat(contrat.estEnRetardAu(le(15))).isFalse();
        assertThat(contrat.estEnRetardAu(le(16))).isTrue();
    }

    @Test
    void seul_un_contrat_en_cours_peut_etre_detecte_en_retard() {
        assertThat(contratDansLEtat(EN_ATTENTE).estEnRetardAu(le(20))).isFalse();
        assertThat(contratDansLEtat(TERMINE).estEnRetardAu(le(20))).isFalse();
        assertThat(contratDansLEtat(EN_RETARD).estEnRetardAu(le(20))).isFalse();
    }

    // ------------------------------------------------------------------ occupation du véhicule

    @ParameterizedTest
    @EnumSource(value = EtatContrat.class, names = {"EN_ATTENTE", "EN_COURS", "EN_RETARD"})
    void un_contrat_actif_occupe_le_vehicule_sur_sa_periode(EtatContrat etat) {
        Contrat contrat = contratDansLEtat(etat);

        assertThat(contrat.occupeLeVehiculeSur(periode(14, 20), le(12))).isTrue();
        assertThat(contrat.occupeLeVehiculeSur(periode(1, 9), le(12))).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = EtatContrat.class, names = {"TERMINE", "ANNULE"})
    void un_contrat_termine_ou_annule_n_occupe_plus_le_vehicule(EtatContrat etat) {
        assertThat(contratDansLEtat(etat).occupeLeVehiculeSur(periode(10, 15), le(12))).isFalse();
    }

    @Test
    void un_contrat_en_retard_occupe_le_vehicule_jusqu_a_aujourd_hui_inclus() {
        Contrat enRetard = contratDansLEtat(EN_RETARD); // devait finir le 15, nous sommes le 20

        // Louer du 18 au 22 est impossible : le véhicule n'est toujours pas revenu.
        assertThat(enRetard.occupeLeVehiculeSur(periode(18, 22), le(20))).isTrue();
        // Louer à partir de demain reste possible : on parie sur le retour du véhicule
        // (et si le retard dure, le nouveau contrat sera annulé le jour venu).
        assertThat(enRetard.occupeLeVehiculeSur(periode(21, 25), le(20))).isFalse();
    }
}
