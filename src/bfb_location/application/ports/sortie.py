"""Ports de sortie : ce dont l'application a besoin pour fonctionner.

Ce sont de simples interfaces exprimées avec les mots du métier. L'application ne sait pas
(et ne veut pas savoir) si les données sont rangées dans une base SQL, un fichier ou la
mémoire : c'est l'affaire de l'adaptateur qui implémente le port.
"""

from __future__ import annotations

from abc import ABC, abstractmethod
from datetime import date

from bfb_location.domain.client import Client, ClientId, NumeroPermis
from bfb_location.domain.contrat import Contrat, ContratId, EtatContrat, FiltreContrats
from bfb_location.domain.vehicule import EtatVehicule, Immatriculation, Vehicule, VehiculeId


class ClientRepository(ABC):
    """Conserver et retrouver les clients."""

    @abstractmethod
    def enregistrer(self, client: Client) -> Client:
        """Crée ou met à jour le client."""

    @abstractmethod
    def trouver_par_id(self, id: ClientId) -> Client | None: ...

    @abstractmethod
    def trouver_par_identite(self, nom_normalise: str, prenom_normalise: str,
                             date_naissance: date) -> Client | None:
        """Recherche par identité (nom et prénom sous leur forme normalisée) : sert à la règle d'unicité."""

    @abstractmethod
    def trouver_par_numero_permis(self, numero_permis: NumeroPermis) -> Client | None:
        """Recherche par numéro de permis : sert à la règle « un permis = un seul client »."""

    @abstractmethod
    def lister_tous(self) -> list[Client]: ...

    @abstractmethod
    def supprimer(self, id: ClientId) -> None: ...


class VehiculeRepository(ABC):
    """Conserver et retrouver les véhicules."""

    @abstractmethod
    def enregistrer(self, vehicule: Vehicule) -> Vehicule:
        """Crée ou met à jour le véhicule."""

    @abstractmethod
    def trouver_par_id(self, id: VehiculeId) -> Vehicule | None: ...

    @abstractmethod
    def trouver_par_id_avec_verrou(self, id: VehiculeId) -> Vehicule | None:
        """Charge le véhicule en le réservant pour la transaction en cours : tant qu'elle n'est pas
        terminée, aucune autre opération ne peut verrouiller ce même véhicule.

        C'est ce qui empêche la double réservation : si deux personnes louent le même véhicule
        au même instant, la seconde attend la fin de la première, puis constate que le véhicule
        est déjà pris. Tous les cas d'usage qui touchent aux contrats d'un véhicule passent par ici.
        """

    @abstractmethod
    def trouver_par_immatriculation(self, immatriculation: Immatriculation) -> Vehicule | None:
        """Recherche par immatriculation : sert à la règle d'unicité."""

    @abstractmethod
    def lister_tous(self) -> list[Vehicule]: ...

    @abstractmethod
    def lister_par_etat(self, etat: EtatVehicule) -> list[Vehicule]: ...

    @abstractmethod
    def supprimer(self, id: VehiculeId) -> None: ...


class ContratRepository(ABC):
    """Conserver et retrouver les contrats."""

    @abstractmethod
    def enregistrer(self, contrat: Contrat) -> Contrat:
        """Crée ou met à jour le contrat."""

    @abstractmethod
    def trouver_par_id(self, id: ContratId) -> Contrat | None: ...

    @abstractmethod
    def rechercher(self, filtre: FiltreContrats) -> list[Contrat]:
        """Contrats correspondant au filtre, du plus ancien au plus récent (par date de début)."""

    @abstractmethod
    def lister_par_etat(self, etat: EtatContrat) -> list[Contrat]:
        """Contrats dans un état donné, triés par date de début."""

    @abstractmethod
    def lister_actifs_du_vehicule(self, vehicule_id: VehiculeId) -> list[Contrat]:
        """Contrats actifs (en attente, en cours, en retard) d'un véhicule : ceux qui comptent pour sa disponibilité."""

    @abstractmethod
    def lister_actifs(self) -> list[Contrat]:
        """Tous les contrats actifs du parc (pour calculer les véhicules libres sur une période)."""

    @abstractmethod
    def existe_pour_client(self, client_id: ClientId) -> bool: ...

    @abstractmethod
    def existe_pour_vehicule(self, vehicule_id: VehiculeId) -> bool: ...


class Horloge(ABC):
    """« Quel jour sommes-nous ? »

    Le sujet demande de gérer « le temps qui passe » (retards, démarrages). Si le code métier
    appelait directement ``date.today()``, il serait impossible de tester un retard sans
    attendre réellement plusieurs jours. En passant par ce port, les tests et la démonstration
    peuvent fournir la date de leur choix.
    """

    @abstractmethod
    def aujourdhui(self) -> date:
        """La date du jour, dans le fuseau horaire de l'entreprise."""
