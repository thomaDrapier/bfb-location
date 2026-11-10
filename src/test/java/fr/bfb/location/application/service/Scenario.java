package fr.bfb.location.application.service;

import fr.bfb.location.application.port.entree.DemandeDeLocation;
import fr.bfb.location.application.port.entree.DonneesClient;
import fr.bfb.location.application.port.entree.DonneesVehicule;
import fr.bfb.location.application.support.ClientRepositoryEnMemoire;
import fr.bfb.location.application.support.ContratRepositoryEnMemoire;
import fr.bfb.location.application.support.HorlogeFixe;
import fr.bfb.location.application.support.VehiculeRepositoryEnMemoire;
import fr.bfb.location.domain.client.Client;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Motorisation;
import fr.bfb.location.domain.vehicule.Vehicule;
import java.time.LocalDate;

/**
 * Banc d'essai commun aux tests des cas d'usage.
 *
 * <p>Il assemble les VRAIS services applicatifs avec de FAUX adaptateurs en mémoire et une
 * horloge que l'on fait avancer à la main. Aucun Spring, aucune base : c'est l'architecture
 * hexagonale qui rend cela possible, puisque les services ne dépendent que de ports.</p>
 */
class Scenario {

    static final LocalDate JOUR_J = LocalDate.of(2026, 12, 1);

    final HorlogeFixe horloge = new HorlogeFixe(JOUR_J);
    final ClientRepositoryEnMemoire depotClients = new ClientRepositoryEnMemoire();
    final VehiculeRepositoryEnMemoire depotVehicules = new VehiculeRepositoryEnMemoire();
    final ContratRepositoryEnMemoire depotContrats = new ContratRepositoryEnMemoire();

    final ClientService clients = new ClientService(depotClients, depotContrats, horloge);
    final VehiculeService vehicules = new VehiculeService(depotVehicules, depotContrats, horloge);
    final ContratService contrats = new ContratService(depotContrats, depotClients, depotVehicules, horloge);
    final ActualisationContratsService actualisation =
            new ActualisationContratsService(depotContrats, depotVehicules, horloge);

    static DonneesClient marie() {
        return new DonneesClient("Dupont", "Marie", LocalDate.of(1990, 4, 12), "12AB34567",
                "12 rue de la Paix", "75002", "Paris", "France");
    }

    static DonneesClient karim() {
        return new DonneesClient("Benali", "Karim", LocalDate.of(1985, 11, 3), "98ZX76543",
                "5 avenue Jean Jaurès", "69007", "Lyon", "France");
    }

    static DonneesVehicule clio() {
        return new DonneesVehicule("Renault", "Clio", Motorisation.ESSENCE, "Bleu", "AB-123-CD",
                LocalDate.of(2023, 6, 15));
    }

    static DonneesVehicule peugeot() {
        return new DonneesVehicule("Peugeot", "308", Motorisation.DIESEL, "Gris", "EF-456-GH",
                LocalDate.of(2022, 3, 1));
    }

    /** Jour J + n jours. */
    static LocalDate jour(int n) {
        return JOUR_J.plusDays(n);
    }

    /** Réserve le véhicule pour le client, de J+debut à J+fin inclus. */
    Contrat louer(Client client, Vehicule vehicule, int debut, int fin) {
        return contrats.creer(new DemandeDeLocation(client.id(), vehicule.id(), jour(debut), jour(fin)));
    }

    /** Relit l'état d'un contrat tel qu'il est enregistré. */
    EtatContrat etatDe(Contrat contrat) {
        return contrats.trouver(contrat.id()).etat();
    }

    /** Relit l'état d'un véhicule tel qu'il est enregistré. */
    EtatVehicule etatDe(Vehicule vehicule) {
        return vehicules.trouver(vehicule.id()).etat();
    }
}
