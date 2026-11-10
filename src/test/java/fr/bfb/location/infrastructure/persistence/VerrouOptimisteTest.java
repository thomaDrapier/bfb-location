package fr.bfb.location.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.bfb.location.application.port.entree.ClientUseCases;
import fr.bfb.location.application.port.entree.ContratUseCases;
import fr.bfb.location.application.port.entree.DemandeDeLocation;
import fr.bfb.location.application.port.entree.DonneesClient;
import fr.bfb.location.application.port.entree.DonneesVehicule;
import fr.bfb.location.application.port.entree.VehiculeUseCases;
import fr.bfb.location.application.port.sortie.ContratRepository;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.ContratId;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.vehicule.Motorisation;
import fr.bfb.location.domain.vehicule.Vehicule;
import fr.bfb.location.infrastructure.horloge.HorlogeReglable;
import java.time.LocalDate;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Verrou optimiste : une opération qui a lu un contrat ne peut pas l'écraser si, entre sa lecture
 * et son écriture, une autre opération l'a modifié. La colonne {@code version} sert de témoin.
 */
@SpringBootTest
@ActiveProfiles("test")
class VerrouOptimisteTest {

    private static final LocalDate JOUR_J = LocalDate.of(2026, 12, 1);

    @Autowired
    private ClientUseCases clients;
    @Autowired
    private VehiculeUseCases vehicules;
    @Autowired
    private ContratUseCases contrats;
    @Autowired
    private ContratRepository depotContrats;
    @Autowired
    private PlatformTransactionManager transactions;
    @Autowired
    private HorlogeReglable horloge;
    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void repartirDeZero() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("DELETE FROM contrat");
        jdbc.update("DELETE FROM vehicule");
        jdbc.update("DELETE FROM client");
        horloge.reglerSur(JOUR_J);
    }

    @Test
    void une_ecriture_fondee_sur_une_lecture_perimee_est_refusee() {
        Client marie = clients.creer(new DonneesClient("Dupont", "Marie", LocalDate.of(1990, 4, 12), "12AB34567",
                "12 rue de la Paix", "75002", "Paris", "France"));
        Vehicule clio = vehicules.creer(new DonneesVehicule("Renault", "Clio", Motorisation.ESSENCE, "Bleu",
                "AB-123-CD", LocalDate.of(2023, 6, 15)));
        ContratId id = contrats.creer(new DemandeDeLocation(marie.id(), clio.id(),
                JOUR_J.plusDays(5), JOUR_J.plusDays(8))).id();

        TransactionTemplate operationLente = new TransactionTemplate(transactions);
        TransactionTemplate operationRapide = new TransactionTemplate(transactions);
        operationRapide.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> operationLente.executeWithoutResult(transaction -> {
            // 1. L'opération lente lit le contrat : il est EN_ATTENTE.
            Contrat lu = depotContrats.trouverParId(id).orElseThrow();
            // 2. Pendant ce temps, une autre opération annule ce contrat et valide sa transaction.
            operationRapide.executeWithoutResult(autre -> contrats.annuler(id, "Annulé entre-temps"));
            // 3. L'opération lente veut démarrer le contrat, sur la foi de ce qu'elle avait lu.
            lu.demarrer();
            depotContrats.enregistrer(lu);
        })).isInstanceOf(OptimisticLockingFailureException.class);

        // L'annulation n'a pas été écrasée.
        assertThat(contrats.trouver(id).etat()).isEqualTo(EtatContrat.ANNULE);
    }
}
