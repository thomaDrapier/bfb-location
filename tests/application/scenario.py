"""Banc d'essai commun aux tests des cas d'usage.

Il assemble les VRAIS services applicatifs avec de FAUX adaptateurs en mémoire et une horloge que
l'on fait avancer à la main. Aucun serveur, aucune base : c'est l'architecture hexagonale qui rend
cela possible, puisque les services ne dépendent que de ports.
"""

from __future__ import annotations

from datetime import date, timedelta
from functools import singledispatchmethod

from bfb_location.application.ports.entree import DemandeDeLocation, DonneesClient, DonneesVehicule
from bfb_location.application.services.actualisation import ActualisationContratsService
from bfb_location.application.services.client import ClientService
from bfb_location.application.services.contrat import ContratService
from bfb_location.application.services.vehicule import VehiculeService
from bfb_location.domain.client import Client
from bfb_location.domain.contrat import Contrat, EtatContrat
from bfb_location.domain.vehicule import EtatVehicule, Motorisation, Vehicule

from .support import ClientRepositoryEnMemoire, ContratRepositoryEnMemoire, HorlogeFixe, VehiculeRepositoryEnMemoire

JOUR_J = date(2026, 12, 1)


def jour(n: int) -> date:
    """Jour J + n jours."""
    return JOUR_J + timedelta(days=n)


def marie() -> DonneesClient:
    return DonneesClient("Dupont", "Marie", date(1990, 4, 12), "12AB34567",
                         "12 rue de la Paix", "75002", "Paris", "France")


def karim() -> DonneesClient:
    return DonneesClient("Benali", "Karim", date(1985, 11, 3), "98ZX76543",
                         "5 avenue Jean Jaurès", "69007", "Lyon", "France")


def clio() -> DonneesVehicule:
    return DonneesVehicule("Renault", "Clio", Motorisation.ESSENCE, "Bleu", "AB-123-CD", date(2023, 6, 15))


def peugeot() -> DonneesVehicule:
    return DonneesVehicule("Peugeot", "308", Motorisation.DIESEL, "Gris", "EF-456-GH", date(2022, 3, 1))


class Scenario:

    def __init__(self) -> None:
        self.horloge = HorlogeFixe(JOUR_J)
        self.depot_clients = ClientRepositoryEnMemoire()
        self.depot_vehicules = VehiculeRepositoryEnMemoire()
        self.depot_contrats = ContratRepositoryEnMemoire()

        self.clients = ClientService(self.depot_clients, self.depot_contrats, self.horloge)
        self.vehicules = VehiculeService(self.depot_vehicules, self.depot_contrats, self.horloge)
        self.contrats = ContratService(self.depot_contrats, self.depot_clients, self.depot_vehicules, self.horloge)
        self.actualisation = ActualisationContratsService(self.depot_contrats, self.depot_vehicules, self.horloge)

    def louer(self, client: Client, vehicule: Vehicule, debut: int, fin: int) -> Contrat:
        """Réserve le véhicule pour le client, de J+debut à J+fin inclus."""
        return self.contrats.creer(DemandeDeLocation(client.id, vehicule.id, jour(debut), jour(fin)))

    @singledispatchmethod
    def etat_de(self, objet: object) -> object:
        raise TypeError(objet)

    @etat_de.register
    def _(self, contrat: Contrat) -> EtatContrat:
        """Relit l'état d'un contrat tel qu'il est enregistré."""
        return self.contrats.trouver(contrat.id).etat

    @etat_de.register
    def _(self, vehicule: Vehicule) -> EtatVehicule:
        """Relit l'état d'un véhicule tel qu'il est enregistré."""
        return self.vehicules.trouver(vehicule.id).etat
