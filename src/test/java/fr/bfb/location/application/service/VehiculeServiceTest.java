package fr.bfb.location.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.application.port.entree.DonneesVehicule;
import fr.bfb.location.application.port.entree.VehiculeUseCases.ResultatPanne;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.commun.ConflitException;
import fr.bfb.location.domain.commun.IntrouvableException;
import fr.bfb.location.domain.commun.RegleMetierException;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.contrat.Periode;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Motorisation;
import fr.bfb.location.domain.vehicule.Vehicule;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class VehiculeServiceTest {

    private final Scenario s = new Scenario();

    // Règle : « un véhicule doit être unique (par son numéro d'immatriculation) ».
    @Test
    void deux_vehicules_ne_peuvent_pas_avoir_la_meme_immatriculation() {
        s.vehicules.creer(Scenario.clio());
        DonneesVehicule memePlaque = new DonneesVehicule("Citroën", "C3", Motorisation.DIESEL, "Noir", "ab 123 cd",
                LocalDate.of(2024, 1, 1));

        assertThatThrownBy(() -> s.vehicules.creer(memePlaque))
                .isInstanceOf(ConflitException.class)
                .extracting("code").isEqualTo("IMMATRICULATION_DEJA_UTILISEE");
        assertThat(s.vehicules.lister(null)).hasSize(1);
    }

    @Test
    void la_fiche_d_un_vehicule_peut_etre_modifiee_sans_toucher_a_son_etat() {
        Vehicule clio = s.vehicules.creer(Scenario.clio());
        DonneesVehicule repeinte = new DonneesVehicule("Renault", "Clio", Motorisation.ESSENCE, "Vert", "AB-123-CD",
                LocalDate.of(2023, 6, 15));

        Vehicule modifiee = s.vehicules.modifier(clio.id(), repeinte);

        assertThat(modifiee.couleur()).isEqualTo("Vert");
        assertThat(modifiee.etat()).isEqualTo(EtatVehicule.DISPONIBLE);
    }

    @Test
    void une_modification_ne_peut_pas_reprendre_la_plaque_d_un_autre_vehicule() {
        s.vehicules.creer(Scenario.clio());
        Vehicule peugeot = s.vehicules.creer(Scenario.peugeot());
        DonneesVehicule plaqueDeLaClio = new DonneesVehicule("Peugeot", "308", Motorisation.DIESEL, "Gris",
                "AB-123-CD", LocalDate.of(2022, 3, 1));

        assertThatThrownBy(() -> s.vehicules.modifier(peugeot.id(), plaqueDeLaClio))
                .isInstanceOf(ConflitException.class);
    }

    @Test
    void les_vehicules_peuvent_etre_filtres_par_etat() {
        Vehicule clio = s.vehicules.creer(Scenario.clio());
        s.vehicules.creer(Scenario.peugeot());
        s.vehicules.declarerEnPanne(clio.id());

        assertThat(s.vehicules.lister(EtatVehicule.EN_PANNE)).extracting(Vehicule::id).containsExactly(clio.id());
        assertThat(s.vehicules.lister(EtatVehicule.DISPONIBLE)).hasSize(1);
        assertThat(s.vehicules.lister(null)).hasSize(2);
    }

    // Règle : « si un véhicule est déclaré en panne, les contrats associés qui seraient en attente
    // doivent être annulés automatiquement ».
    @Test
    void une_panne_annule_tous_les_contrats_en_attente_du_vehicule() {
        Client marie = s.clients.creer(Scenario.marie());
        Client karim = s.clients.creer(Scenario.karim());
        Vehicule clio = s.vehicules.creer(Scenario.clio());
        Contrat premier = s.louer(marie, clio, 3, 5);
        Contrat second = s.louer(karim, clio, 10, 12);

        ResultatPanne resultat = s.vehicules.declarerEnPanne(clio.id());

        assertThat(resultat.vehicule().etat()).isEqualTo(EtatVehicule.EN_PANNE);
        assertThat(resultat.contratsAnnules()).extracting(Contrat::id).containsExactly(premier.id(), second.id());
        assertThat(resultat.contratsInterrompus()).isEmpty();
        assertThat(s.etatDe(clio)).isEqualTo(EtatVehicule.EN_PANNE);
        assertThat(s.etatDe(premier)).isEqualTo(EtatContrat.ANNULE);
        assertThat(s.etatDe(second)).isEqualTo(EtatContrat.ANNULE);
        assertThat(s.contrats.trouver(premier.id()).motifCloture()).contains("panne");
    }

    @Test
    void une_panne_ne_touche_pas_aux_contrats_des_autres_vehicules() {
        Client marie = s.clients.creer(Scenario.marie());
        Vehicule clio = s.vehicules.creer(Scenario.clio());
        Vehicule peugeot = s.vehicules.creer(Scenario.peugeot());
        Contrat surLaPeugeot = s.louer(marie, peugeot, 3, 5);

        s.vehicules.declarerEnPanne(clio.id());

        assertThat(s.etatDe(surLaPeugeot)).isEqualTo(EtatContrat.EN_ATTENTE);
    }

    // Règle proposée : une panne pendant la location clôture le contrat en cours.
    @Test
    void une_panne_pendant_la_location_cloture_le_contrat_en_cours_et_annule_les_suivants() {
        Client marie = s.clients.creer(Scenario.marie());
        Client karim = s.clients.creer(Scenario.karim());
        Vehicule clio = s.vehicules.creer(Scenario.clio());
        Contrat enCours = s.louer(marie, clio, 0, 4);     // démarre aujourd'hui
        Contrat suivant = s.louer(karim, clio, 6, 9);
        s.horloge.avancerDe(2);

        ResultatPanne resultat = s.vehicules.declarerEnPanne(clio.id());

        assertThat(resultat.contratsInterrompus()).extracting(Contrat::id).containsExactly(enCours.id());
        assertThat(resultat.contratsAnnules()).extracting(Contrat::id).containsExactly(suivant.id());
        Contrat cloture = s.contrats.trouver(enCours.id());
        assertThat(cloture.etat()).isEqualTo(EtatContrat.TERMINE);
        assertThat(cloture.dateRetourEffective()).isEqualTo(Scenario.jour(2));
        assertThat(cloture.motifCloture()).contains("panne");
    }

    @Test
    void un_vehicule_repare_redevient_disponible_mais_les_contrats_annules_le_restent() {
        Client marie = s.clients.creer(Scenario.marie());
        Vehicule clio = s.vehicules.creer(Scenario.clio());
        Contrat contrat = s.louer(marie, clio, 3, 5);
        s.vehicules.declarerEnPanne(clio.id());

        Vehicule repare = s.vehicules.remettreEnService(clio.id());

        assertThat(repare.etat()).isEqualTo(EtatVehicule.DISPONIBLE);
        assertThat(s.etatDe(contrat)).isEqualTo(EtatContrat.ANNULE);
    }

    @Test
    void la_recherche_de_disponibilites_ecarte_les_vehicules_en_panne_ou_deja_reserves() {
        Client marie = s.clients.creer(Scenario.marie());
        Vehicule clio = s.vehicules.creer(Scenario.clio());
        Vehicule peugeot = s.vehicules.creer(Scenario.peugeot());
        Vehicule yaris = s.vehicules.creer(new DonneesVehicule("Toyota", "Yaris", Motorisation.HYBRIDE, "Rouge",
                "MN-012-OP", LocalDate.of(2024, 9, 5)));
        s.louer(marie, clio, 5, 8);
        s.vehicules.declarerEnPanne(peugeot.id());

        Periode chevauchante = new Periode(Scenario.jour(7), Scenario.jour(10));
        Periode libre = new Periode(Scenario.jour(9), Scenario.jour(12));

        assertThat(s.vehicules.listerLouables(chevauchante)).extracting(Vehicule::id).containsExactly(yaris.id());
        assertThat(s.vehicules.listerLouables(libre)).extracting(Vehicule::id)
                .containsExactlyInAnyOrder(clio.id(), yaris.id());
    }

    @Test
    void un_vehicule_qui_a_des_contrats_ne_peut_pas_etre_supprime() {
        Client marie = s.clients.creer(Scenario.marie());
        Vehicule clio = s.vehicules.creer(Scenario.clio());
        s.louer(marie, clio, 5, 8);

        assertThatThrownBy(() -> s.vehicules.supprimer(clio.id()))
                .isInstanceOf(RegleMetierException.class)
                .extracting("code").isEqualTo("VEHICULE_AVEC_CONTRATS");
    }

    @Test
    void un_vehicule_sans_contrat_peut_etre_supprime() {
        Vehicule clio = s.vehicules.creer(Scenario.clio());

        s.vehicules.supprimer(clio.id());

        assertThat(s.vehicules.lister(null)).isEmpty();
    }

    @Test
    void un_vehicule_inconnu_est_signale() {
        assertThatThrownBy(() -> s.vehicules.declarerEnPanne(VehiculeId.generer()))
                .isInstanceOf(IntrouvableException.class)
                .extracting("code").isEqualTo("VEHICULE_INTROUVABLE");
    }
}
