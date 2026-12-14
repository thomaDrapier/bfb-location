"""Faux adaptateurs en mémoire, pour tester les cas d'usage sans base de données.

Ce sont des adaptateurs comme les autres : ils implémentent les mêmes ports que les adaptateurs
SQLAlchemy. Ils rangent et rendent des *copies*, comme le ferait une vraie base : un test qui
oublierait d'appeler ``enregistrer`` ne verrait pas ses modifications conservées.
"""

from __future__ import annotations

from collections.abc import Callable
from datetime import date, timedelta

from bfb_location.application.ports.sortie import ClientRepository, ContratRepository, Horloge, VehiculeRepository
from bfb_location.domain.client import Client, ClientId, NumeroPermis
from bfb_location.domain.contrat import Contrat, ContratId, EtatContrat, FiltreContrats
from bfb_location.domain.vehicule import EtatVehicule, Immatriculation, Vehicule, VehiculeId


def _copie_client(c: Client) -> Client:
    return Client.reconstituer(c.id, c.nom, c.prenom, c.date_naissance, c.numero_permis, c.adresse)


def _copie_vehicule(v: Vehicule) -> Vehicule:
    return Vehicule.reconstituer(v.id, v.marque, v.modele, v.motorisation, v.couleur, v.immatriculation,
                                 v.date_acquisition, v.etat)


def _copie_contrat(c: Contrat) -> Contrat:
    return Contrat.reconstituer(c.id, c.client_id, c.vehicule_id, c.periode, c.etat, c.date_retour_effective,
                                c.motif_cloture)


class ClientRepositoryEnMemoire(ClientRepository):

    def __init__(self) -> None:
        self._clients: dict[ClientId, Client] = {}

    def enregistrer(self, client: Client) -> Client:
        self._clients[client.id] = _copie_client(client)
        return client

    def trouver_par_id(self, id: ClientId) -> Client | None:
        client = self._clients.get(id)
        return _copie_client(client) if client else None

    def trouver_par_identite(self, nom_normalise: str, prenom_normalise: str, date_naissance: date) -> Client | None:
        return next((_copie_client(c) for c in self._clients.values()
                     if c.nom_normalise == nom_normalise and c.prenom_normalise == prenom_normalise
                     and c.date_naissance == date_naissance), None)

    def trouver_par_numero_permis(self, numero_permis: NumeroPermis) -> Client | None:
        return next((_copie_client(c) for c in self._clients.values() if c.numero_permis == numero_permis), None)

    def lister_tous(self) -> list[Client]:
        return [_copie_client(c) for c in self._clients.values()]

    def supprimer(self, id: ClientId) -> None:
        self._clients.pop(id, None)


class VehiculeRepositoryEnMemoire(VehiculeRepository):

    def __init__(self) -> None:
        self._vehicules: dict[VehiculeId, Vehicule] = {}

    def enregistrer(self, vehicule: Vehicule) -> Vehicule:
        self._vehicules[vehicule.id] = _copie_vehicule(vehicule)
        return vehicule

    def trouver_par_id(self, id: VehiculeId) -> Vehicule | None:
        vehicule = self._vehicules.get(id)
        return _copie_vehicule(vehicule) if vehicule else None

    def trouver_par_id_avec_verrou(self, id: VehiculeId) -> Vehicule | None:
        # En mémoire et sur un seul fil d'exécution, il n'y a rien à verrouiller.
        return self.trouver_par_id(id)

    def trouver_par_immatriculation(self, immatriculation: Immatriculation) -> Vehicule | None:
        return next((_copie_vehicule(v) for v in self._vehicules.values()
                     if v.immatriculation == immatriculation), None)

    def lister_tous(self) -> list[Vehicule]:
        return [_copie_vehicule(v) for v in self._vehicules.values()]

    def lister_par_etat(self, etat: EtatVehicule) -> list[Vehicule]:
        return [_copie_vehicule(v) for v in self._vehicules.values() if v.etat is etat]

    def supprimer(self, id: VehiculeId) -> None:
        self._vehicules.pop(id, None)


class ContratRepositoryEnMemoire(ContratRepository):

    def __init__(self) -> None:
        self._contrats: dict[ContratId, Contrat] = {}

    def enregistrer(self, contrat: Contrat) -> Contrat:
        self._contrats[contrat.id] = _copie_contrat(contrat)
        return contrat

    def trouver_par_id(self, id: ContratId) -> Contrat | None:
        contrat = self._contrats.get(id)
        return _copie_contrat(contrat) if contrat else None

    def rechercher(self, filtre: FiltreContrats) -> list[Contrat]:
        return self._lister(filtre.accepte)

    def lister_par_etat(self, etat: EtatContrat) -> list[Contrat]:
        return self._lister(lambda c: c.etat is etat)

    def lister_actifs_du_vehicule(self, vehicule_id: VehiculeId) -> list[Contrat]:
        return self._lister(lambda c: c.etat.est_actif and c.vehicule_id == vehicule_id)

    def lister_actifs(self) -> list[Contrat]:
        return self._lister(lambda c: c.etat.est_actif)

    def existe_pour_client(self, client_id: ClientId) -> bool:
        return any(c.client_id == client_id for c in self._contrats.values())

    def existe_pour_vehicule(self, vehicule_id: VehiculeId) -> bool:
        return any(c.vehicule_id == vehicule_id for c in self._contrats.values())

    def _lister(self, critere: Callable[[Contrat], bool]) -> list[Contrat]:
        retenus = sorted((c for c in self._contrats.values() if critere(c)), key=lambda c: c.periode.debut)
        return [_copie_contrat(c) for c in retenus]


class HorlogeFixe(Horloge):
    """Horloge de test : elle donne la date qu'on lui a fixée, et on peut l'avancer à volonté."""

    def __init__(self, jour: date) -> None:
        self._jour = jour

    def aujourdhui(self) -> date:
        return self._jour

    def avancer_de(self, jours: int) -> None:
        self._jour += timedelta(days=jours)
