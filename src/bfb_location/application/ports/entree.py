"""Ports d'entrée : tout ce que le monde extérieur peut demander à l'application.

L'API REST (et demain une interface graphique, un import de fichier, un bus de messages…)
ne connaît que ces interfaces : elle ignore comment les cas d'usage sont réalisés.
"""

from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass
from datetime import date

from bfb_location.domain.client import Client, ClientId
from bfb_location.domain.contrat import Contrat, ContratId, FiltreContrats, Periode
from bfb_location.domain.vehicule import EtatVehicule, Motorisation, Vehicule, VehiculeId

# ---------------------------------------------------------------------------------------- données d'entrée


@dataclass(frozen=True)
class DonneesClient:
    """Informations saisies pour créer ou modifier un client.

    Ce sont des données brutes (textes, dates) : elles n'ont encore subi aucun contrôle métier.
    C'est le cas d'usage qui les transforme en objets du domaine, lesquels valident leurs invariants.
    """

    nom: str | None
    prenom: str | None
    date_naissance: date | None
    numero_permis: str | None
    rue: str | None
    code_postal: str | None
    ville: str | None
    pays: str | None


@dataclass(frozen=True)
class DonneesVehicule:
    """Informations saisies pour créer ou modifier un véhicule.
    L'état n'en fait pas partie : il ne change que par les actions métier (panne, location…)."""

    marque: str | None
    modele: str | None
    motorisation: Motorisation | None
    couleur: str | None
    immatriculation: str | None
    date_acquisition: date | None


@dataclass(frozen=True)
class DemandeDeLocation:
    """Demande de création d'un contrat : qui loue quoi, du ``date_debut`` au ``date_fin`` inclus."""

    client_id: ClientId | None
    vehicule_id: VehiculeId | None
    date_debut: date | None
    date_fin: date | None


# ---------------------------------------------------------------------------------------- résultats


@dataclass(frozen=True)
class ResultatPanne:
    """Ce qu'a provoqué une déclaration de panne."""

    vehicule: Vehicule
    contrats_annules: list[Contrat]
    contrats_interrompus: list[Contrat]


@dataclass(frozen=True)
class Rapport:
    """Ce que l'actualisation des contrats (« le temps qui passe ») a changé."""

    date: date
    demarres: list[Contrat]
    passes_en_retard: list[Contrat]
    annules: list[Contrat]

    def a_change_quelque_chose(self) -> bool:
        return bool(self.demarres or self.passes_en_retard or self.annules)


# ---------------------------------------------------------------------------------------- cas d'usage


class ClientUseCases(ABC):
    """Tout ce que le monde extérieur peut demander à propos des clients."""

    @abstractmethod
    def creer(self, donnees: DonneesClient) -> Client:
        """Crée un client. Refusé si un client de même identité ou de même permis existe déjà."""

    @abstractmethod
    def modifier(self, id: ClientId, donnees: DonneesClient) -> Client:
        """Modifie un client, en revérifiant les règles d'unicité."""

    @abstractmethod
    def trouver(self, id: ClientId) -> Client: ...

    @abstractmethod
    def lister(self) -> list[Client]: ...

    @abstractmethod
    def supprimer(self, id: ClientId) -> None:
        """Supprime un client. Refusé s'il possède des contrats (on ne casse pas l'historique)."""


class VehiculeUseCases(ABC):
    """Tout ce que le monde extérieur peut demander à propos des véhicules."""

    @abstractmethod
    def creer(self, donnees: DonneesVehicule) -> Vehicule:
        """Ajoute un véhicule au parc. Refusé si l'immatriculation existe déjà."""

    @abstractmethod
    def modifier(self, id: VehiculeId, donnees: DonneesVehicule) -> Vehicule:
        """Modifie la fiche d'un véhicule (pas son état), en revérifiant l'unicité de l'immatriculation."""

    @abstractmethod
    def trouver(self, id: VehiculeId) -> Vehicule: ...

    @abstractmethod
    def lister(self, etat: EtatVehicule | None = None) -> list[Vehicule]:
        """Liste les véhicules ; ``etat`` est facultatif (``None`` = tous)."""

    @abstractmethod
    def lister_louables(self, periode: Periode) -> list[Vehicule]:
        """Liste les véhicules que l'on peut louer sur toute la période demandée."""

    @abstractmethod
    def declarer_en_panne(self, id: VehiculeId) -> ResultatPanne:
        """Déclare le véhicule en panne et applique les conséquences sur ses contrats :
        ceux en attente sont annulés, celui en cours (ou en retard) est clôturé."""

    @abstractmethod
    def remettre_en_service(self, id: VehiculeId) -> Vehicule:
        """Le véhicule est réparé : il redevient disponible."""

    @abstractmethod
    def supprimer(self, id: VehiculeId) -> None:
        """Retire un véhicule du parc. Refusé s'il possède des contrats (on ne casse pas l'historique)."""


class ContratUseCases(ABC):
    """Les actions qu'un utilisateur peut faire sur les contrats de location."""

    @abstractmethod
    def creer(self, demande: DemandeDeLocation) -> Contrat:
        """Crée un contrat de location.
        Refusé si le véhicule est en panne ou déjà réservé sur la période.
        Si la location commence aujourd'hui, le contrat démarre immédiatement."""

    @abstractmethod
    def trouver(self, id: ContratId) -> Contrat: ...

    @abstractmethod
    def rechercher(self, filtre: FiltreContrats) -> list[Contrat]: ...

    @abstractmethod
    def annuler(self, id: ContratId, motif: str | None = None) -> Contrat:
        """Annule un contrat encore en attente. ``motif`` est facultatif."""

    @abstractmethod
    def restituer(self, id: ContratId) -> Contrat:
        """Le client rend le véhicule : le contrat est terminé et le véhicule redevient disponible."""


class ActualisationContratsUseCase(ABC):
    """Appliquer aux contrats les effets « du temps qui passe ».

    Ce cas d'usage n'est pas déclenché par un utilisateur mais par le calendrier : un
    planificateur l'appelle chaque nuit. Il peut aussi être appelé à la demande (API), et
    l'appeler plusieurs fois le même jour ne change rien de plus (il est idempotent).
    """

    @abstractmethod
    def actualiser(self) -> Rapport:
        """Met les contrats à jour à la date du jour :

        - les contrats en attente dont la date de début est arrivée démarrent ;
        - … sauf si le véhicule n'est pas revenu (contrat précédent en retard) : ils sont annulés ;
        - les contrats en cours dont la date de fin est dépassée passent en retard.
        """
