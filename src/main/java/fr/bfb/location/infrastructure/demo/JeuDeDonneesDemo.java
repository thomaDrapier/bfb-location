package fr.bfb.location.infrastructure.demo;

import fr.bfb.location.application.port.entree.ClientUseCases;
import fr.bfb.location.application.port.entree.ContratUseCases;
import fr.bfb.location.application.port.entree.DemandeDeLocation;
import fr.bfb.location.application.port.entree.DonneesClient;
import fr.bfb.location.application.port.entree.DonneesVehicule;
import fr.bfb.location.application.port.entree.VehiculeUseCases;
import fr.bfb.location.application.port.sortie.Horloge;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.vehicule.Motorisation;
import fr.bfb.location.domain.vehicule.Vehicule;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Charge quelques clients, véhicules et contrats d'exemple au démarrage (profil {@code demo}).
 *
 * <p>Les données ne sont pas insérées directement en base : elles passent par les mêmes cas
 * d'usage que l'API. Elles respectent donc forcément toutes les règles métier.</p>
 */
@Component
@ConditionalOnProperty(name = "bfb.demo.jeu-de-donnees", havingValue = "true")
public class JeuDeDonneesDemo implements ApplicationRunner {

    private static final Logger journal = LoggerFactory.getLogger(JeuDeDonneesDemo.class);

    private final ClientUseCases clients;
    private final VehiculeUseCases vehicules;
    private final ContratUseCases contrats;
    private final Horloge horloge;

    public JeuDeDonneesDemo(ClientUseCases clients, VehiculeUseCases vehicules, ContratUseCases contrats,
                            Horloge horloge) {
        this.clients = clients;
        this.vehicules = vehicules;
        this.contrats = contrats;
        this.horloge = horloge;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (!clients.lister().isEmpty() || !vehicules.lister(null).isEmpty()) {
            journal.info("Jeu de données de démonstration : la base contient déjà des données, rien n'est ajouté.");
            return;
        }
        LocalDate aujourdhui = horloge.aujourdhui();

        Client marie = clients.creer(new DonneesClient("Dupont", "Marie", LocalDate.of(1990, 4, 12),
                "12AB34567", "12 rue de la Paix", "75002", "Paris", "France"));
        Client karim = clients.creer(new DonneesClient("Benali", "Karim", LocalDate.of(1985, 11, 3),
                "98ZX76543", "5 avenue Jean Jaurès", "69007", "Lyon", "France"));
        clients.creer(new DonneesClient("Martin", "Hélène", LocalDate.of(1978, 7, 25),
                "45CD67890", "27 quai des Chartrons", "33000", "Bordeaux", "France"));

        Vehicule clio = vehicules.creer(new DonneesVehicule("Renault", "Clio", Motorisation.ESSENCE, "Bleu",
                "AB-123-CD", LocalDate.of(2023, 6, 15)));
        Vehicule peugeot = vehicules.creer(new DonneesVehicule("Peugeot", "308", Motorisation.DIESEL, "Gris",
                "EF-456-GH", LocalDate.of(2022, 3, 1)));
        Vehicule tesla = vehicules.creer(new DonneesVehicule("Tesla", "Model 3", Motorisation.ELECTRIQUE, "Blanc",
                "IJ-789-KL", LocalDate.of(2024, 1, 20)));
        vehicules.creer(new DonneesVehicule("Toyota", "Yaris", Motorisation.HYBRIDE, "Rouge",
                "MN-012-OP", LocalDate.of(2024, 9, 5)));

        // Marie a la Clio dès aujourd'hui et pour 3 jours : le contrat démarre immédiatement (EN_COURS).
        contrats.creer(new DemandeDeLocation(marie.id(), clio.id(), aujourdhui, aujourdhui.plusDays(2)));
        // Karim a réservé la même Clio juste après : son contrat dépend du retour de Marie.
        contrats.creer(new DemandeDeLocation(karim.id(), clio.id(), aujourdhui.plusDays(3), aujourdhui.plusDays(6)));
        // Un client peut louer plusieurs véhicules sur la même période : Marie réserve aussi la Peugeot.
        contrats.creer(new DemandeDeLocation(marie.id(), peugeot.id(), aujourdhui.plusDays(1), aujourdhui.plusDays(4)));
        // Karim a réservé la Tesla dans dix jours : utile pour montrer l'effet d'une panne sur un contrat en attente.
        contrats.creer(new DemandeDeLocation(karim.id(), tesla.id(), aujourdhui.plusDays(10), aujourdhui.plusDays(12)));

        journal.info("Jeu de données de démonstration chargé : 3 clients, 4 véhicules, 4 contrats.");
    }
}
