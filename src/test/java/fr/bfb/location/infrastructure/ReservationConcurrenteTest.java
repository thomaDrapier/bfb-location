package fr.bfb.location.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import fr.bfb.location.application.port.entree.ClientUseCases;
import fr.bfb.location.application.port.entree.ContratUseCases;
import fr.bfb.location.application.port.entree.DemandeDeLocation;
import fr.bfb.location.application.port.entree.DonneesClient;
import fr.bfb.location.application.port.entree.DonneesVehicule;
import fr.bfb.location.application.port.entree.VehiculeUseCases;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.commun.ConflitException;
import fr.bfb.location.domain.contrat.FiltreContrats;
import fr.bfb.location.domain.vehicule.Motorisation;
import fr.bfb.location.domain.vehicule.Vehicule;
import fr.bfb.location.infrastructure.horloge.HorlogeReglable;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * La règle « un véhicule ne peut être loué que par un seul client sur une période donnée »
 * doit tenir même quand plusieurs demandes arrivent exactement au même instant.
 *
 * <p>Sans le verrou posé sur le véhicule, chaque demande vérifierait la disponibilité avant que
 * les autres n'aient enregistré leur contrat : toutes passeraient, et le véhicule serait loué
 * plusieurs fois. Ce test lance huit réservations simultanées et vérifie qu'une seule aboutit.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class ReservationConcurrenteTest {

    private static final LocalDate JOUR_J = LocalDate.of(2026, 12, 1);
    private static final int DEMANDES_SIMULTANEES = 8;

    @Autowired
    private ClientUseCases clients;
    @Autowired
    private VehiculeUseCases vehicules;
    @Autowired
    private ContratUseCases contrats;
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
    void huit_reservations_simultanees_du_meme_vehicule_une_seule_aboutit() throws Exception {
        Vehicule clio = vehicules.creer(new DonneesVehicule("Renault", "Clio", Motorisation.ESSENCE, "Bleu",
                "AB-123-CD", LocalDate.of(2023, 6, 15)));
        List<Client> demandeurs = new ArrayList<>();
        for (int i = 0; i < DEMANDES_SIMULTANEES; i++) {
            demandeurs.add(clients.creer(new DonneesClient("Client" + i, "Test", LocalDate.of(1990, 1, 1),
                    "PERMIS00" + i, "1 rue du Test", "75001", "Paris", "France")));
        }

        // Chaque fil d'exécution attend le signal de départ, pour que toutes les demandes partent ensemble.
        CountDownLatch depart = new CountDownLatch(1);
        ExecutorService executeur = Executors.newFixedThreadPool(DEMANDES_SIMULTANEES);
        List<Future<String>> resultats = new ArrayList<>();
        try {
            for (Client demandeur : demandeurs) {
                Callable<String> demande = () -> {
                    depart.await();
                    try {
                        contrats.creer(new DemandeDeLocation(demandeur.id(), clio.id(),
                                JOUR_J.plusDays(5), JOUR_J.plusDays(8)));
                        return "ACCEPTEE";
                    } catch (ConflitException refus) {
                        return refus.code();
                    }
                };
                resultats.add(executeur.submit(demande));
            }
            depart.countDown();

            List<String> issues = new ArrayList<>();
            for (Future<String> resultat : resultats) {
                issues.add(resultat.get(30, TimeUnit.SECONDS));
            }

            assertThat(issues).filteredOn("ACCEPTEE"::equals).hasSize(1);
            assertThat(issues).filteredOn("VEHICULE_DEJA_LOUE"::equals).hasSize(DEMANDES_SIMULTANEES - 1);
        } finally {
            executeur.shutdownNow();
        }

        // En base, il n'y a bien qu'un seul contrat pour ce véhicule.
        assertThat(contrats.rechercher(new FiltreContrats(null, null, clio.id()))).hasSize(1);
    }
}
