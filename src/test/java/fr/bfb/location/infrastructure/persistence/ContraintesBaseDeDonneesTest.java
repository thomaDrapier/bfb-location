package fr.bfb.location.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Motorisation;
import java.time.LocalDate;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Le dernier rempart : même si l'on contourne les cas d'usage et que l'on écrit directement
 * dans les tables, la base de données refuse les données qui violent les règles du sujet.
 *
 * <p>C'est ce qui protège l'application si deux demandes identiques arrivent au même instant
 * et passent toutes les deux le contrôle applicatif.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class ContraintesBaseDeDonneesTest {

    @Autowired
    private ClientJpaRepository clients;
    @Autowired
    private VehiculeJpaRepository vehicules;
    @Autowired
    private ContratJpaRepository contrats;
    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void repartirDeZero() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("DELETE FROM contrat");
        jdbc.update("DELETE FROM vehicule");
        jdbc.update("DELETE FROM client");
    }

    @Test
    void la_base_refuse_deux_clients_de_meme_identite() {
        clients.saveAndFlush(client("dupont", "marie", LocalDate.of(1990, 4, 12), "PERMIS001"));

        assertThatThrownBy(() -> clients.saveAndFlush(client("dupont", "marie", LocalDate.of(1990, 4, 12), "PERMIS002")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void la_base_refuse_deux_clients_avec_le_meme_numero_de_permis() {
        clients.saveAndFlush(client("dupont", "marie", LocalDate.of(1990, 4, 12), "PERMIS001"));

        assertThatThrownBy(() -> clients.saveAndFlush(client("benali", "karim", LocalDate.of(1985, 11, 3), "PERMIS001")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void la_base_refuse_deux_vehicules_de_meme_immatriculation() {
        vehicules.saveAndFlush(vehicule("AB-123-CD"));

        assertThatThrownBy(() -> vehicules.saveAndFlush(vehicule("AB-123-CD")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void la_base_refuse_un_contrat_sans_client_ni_vehicule_existants() {
        ContratEntity orphelin = contrat(UUID.randomUUID(), UUID.randomUUID(),
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5));

        assertThatThrownBy(() -> contrats.saveAndFlush(orphelin))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void la_base_refuse_un_contrat_dont_la_fin_precede_le_debut() {
        ClientEntity marie = clients.saveAndFlush(client("dupont", "marie", LocalDate.of(1990, 4, 12), "PERMIS001"));
        VehiculeEntity clio = vehicules.saveAndFlush(vehicule("AB-123-CD"));
        ContratEntity incoherent = contrat(marie.id, clio.id, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 1));

        assertThatThrownBy(() -> contrats.saveAndFlush(incoherent))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static ClientEntity client(String nom, String prenom, LocalDate dateNaissance, String permis) {
        ClientEntity ligne = new ClientEntity();
        ligne.id = UUID.randomUUID();
        ligne.nom = nom;
        ligne.prenom = prenom;
        ligne.nomNormalise = nom;
        ligne.prenomNormalise = prenom;
        ligne.dateNaissance = dateNaissance;
        ligne.numeroPermis = permis;
        ligne.adresseRue = "1 rue du Test";
        ligne.adresseCodePostal = "75001";
        ligne.adresseVille = "Paris";
        ligne.adressePays = "France";
        return ligne;
    }

    private static VehiculeEntity vehicule(String immatriculation) {
        VehiculeEntity ligne = new VehiculeEntity();
        ligne.id = UUID.randomUUID();
        ligne.marque = "Renault";
        ligne.modele = "Clio";
        ligne.motorisation = Motorisation.ESSENCE;
        ligne.couleur = "Bleu";
        ligne.immatriculation = immatriculation;
        ligne.dateAcquisition = LocalDate.of(2023, 6, 15);
        ligne.etat = EtatVehicule.DISPONIBLE;
        return ligne;
    }

    private static ContratEntity contrat(UUID clientId, UUID vehiculeId, LocalDate debut, LocalDate fin) {
        ContratEntity ligne = new ContratEntity();
        ligne.id = UUID.randomUUID();
        ligne.clientId = clientId;
        ligne.vehiculeId = vehiculeId;
        ligne.dateDebut = debut;
        ligne.dateFin = fin;
        ligne.etat = EtatContrat.EN_ATTENTE;
        return ligne;
    }
}
