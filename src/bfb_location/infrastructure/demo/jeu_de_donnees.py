"""Charge quelques clients, véhicules et contrats d'exemple au démarrage (profil ``demo``).

Les données ne sont pas insérées directement en base : elles passent par les mêmes cas
d'usage que l'API. Elles respectent donc forcément toutes les règles métier.
"""

from __future__ import annotations

import logging
from datetime import date, timedelta

from bfb_location.application.ports.entree import (
    ClientUseCases,
    ContratUseCases,
    DemandeDeLocation,
    DonneesClient,
    DonneesVehicule,
    VehiculeUseCases,
)
from bfb_location.application.ports.sortie import Horloge
from bfb_location.domain.vehicule import Motorisation

journal = logging.getLogger(__name__)


def charger_jeu_de_donnees(clients: ClientUseCases, vehicules: VehiculeUseCases, contrats: ContratUseCases,
                           horloge: Horloge) -> None:
    if clients.lister() or vehicules.lister():
        journal.info("Jeu de données de démonstration : la base contient déjà des données, rien n'est ajouté.")
        return
    aujourdhui = horloge.aujourdhui()

    def jour(n: int) -> date:
        return aujourdhui + timedelta(days=n)

    marie = clients.creer(DonneesClient("Dupont", "Marie", date(1990, 4, 12), "12AB34567",
                                        "12 rue de la Paix", "75002", "Paris", "France"))
    karim = clients.creer(DonneesClient("Benali", "Karim", date(1985, 11, 3), "98ZX76543",
                                        "5 avenue Jean Jaurès", "69007", "Lyon", "France"))
    clients.creer(DonneesClient("Martin", "Hélène", date(1978, 7, 25), "45CD67890",
                                "27 quai des Chartrons", "33000", "Bordeaux", "France"))

    clio = vehicules.creer(DonneesVehicule("Renault", "Clio", Motorisation.ESSENCE, "Bleu",
                                           "AB-123-CD", date(2023, 6, 15)))
    peugeot = vehicules.creer(DonneesVehicule("Peugeot", "308", Motorisation.DIESEL, "Gris",
                                              "EF-456-GH", date(2022, 3, 1)))
    tesla = vehicules.creer(DonneesVehicule("Tesla", "Model 3", Motorisation.ELECTRIQUE, "Blanc",
                                            "IJ-789-KL", date(2024, 1, 20)))
    vehicules.creer(DonneesVehicule("Toyota", "Yaris", Motorisation.HYBRIDE, "Rouge",
                                    "MN-012-OP", date(2024, 9, 5)))

    # Marie a la Clio dès aujourd'hui et pour 3 jours : le contrat démarre immédiatement (EN_COURS).
    contrats.creer(DemandeDeLocation(marie.id, clio.id, jour(0), jour(2)))
    # Karim a réservé la même Clio juste après : son contrat dépend du retour de Marie.
    contrats.creer(DemandeDeLocation(karim.id, clio.id, jour(3), jour(6)))
    # Un client peut louer plusieurs véhicules sur la même période : Marie réserve aussi la Peugeot.
    contrats.creer(DemandeDeLocation(marie.id, peugeot.id, jour(1), jour(4)))
    # Karim a réservé la Tesla dans dix jours : utile pour montrer l'effet d'une panne sur un contrat en attente.
    contrats.creer(DemandeDeLocation(karim.id, tesla.id, jour(10), jour(12)))

    journal.info("Jeu de données de démonstration chargé : 3 clients, 4 véhicules, 4 contrats.")
