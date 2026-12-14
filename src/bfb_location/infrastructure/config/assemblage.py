"""Assemblage de l'application : c'est ici, et seulement ici, que l'on branche les cas d'usage
(Python pur) sur leurs adaptateurs (base de données, horloge) et que l'on ajoute les transactions.

Les services applicatifs ignorent tout des transactions. Pour qu'ils soient malgré tout
transactionnels, chacun est enveloppé dans un *proxy* : un objet intermédiaire qui ouvre une
transaction avant chaque appel, la valide si tout s'est bien passé, et l'annule entièrement si
une exception est levée. Un cas d'usage est donc « tout ou rien » : par exemple, une panne met
à jour le véhicule ET ses contrats, ou alors ne change rien.
"""

from __future__ import annotations

import functools
import shutil
import tempfile
from collections.abc import Callable
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, TypeVar, cast
from zoneinfo import ZoneInfo

from sqlalchemy import Engine

from bfb_location.application.ports.entree import (
    ActualisationContratsUseCase,
    ClientUseCases,
    ContratUseCases,
    VehiculeUseCases,
)
from bfb_location.application.ports.sortie import Horloge
from bfb_location.application.services.actualisation import ActualisationContratsService
from bfb_location.application.services.client import ClientService
from bfb_location.application.services.contrat import ContratService
from bfb_location.application.services.vehicule import VehiculeService
from bfb_location.infrastructure.config.parametres import Parametres
from bfb_location.infrastructure.horloge import HorlogeReglable, HorlogeSysteme
from bfb_location.infrastructure.persistance.base import GestionnaireTransactions, creer_moteur
from bfb_location.infrastructure.persistance.depots import (
    ClientRepositorySql,
    ContratRepositorySql,
    VehiculeRepositorySql,
)
from bfb_location.infrastructure.persistance.migrations import migrer

P = TypeVar("P")


@dataclass
class Contexte:
    """L'application assemblée : les ports d'entrée prêts à l'emploi, et ce qu'il faut pour les arrêter proprement."""

    parametres: Parametres
    moteur: Engine
    transactions: GestionnaireTransactions
    horloge: Horloge
    clients: ClientUseCases
    vehicules: VehiculeUseCases
    contrats: ContratUseCases
    actualisation: ActualisationContratsUseCase
    _a_l_arret: list[Callable[[], None]] = field(default_factory=list)

    def fermer(self) -> None:
        self.moteur.dispose()
        for action in self._a_l_arret:
            action()


def assembler(parametres: Parametres) -> Contexte:
    a_l_arret: list[Callable[[], None]] = []
    url = parametres.base_de_donnees
    if url is None:
        dossier = tempfile.mkdtemp(prefix="bfb-location-")
        url = f"sqlite:///{Path(dossier) / 'bfb-location.db'}"
        a_l_arret.append(lambda: shutil.rmtree(dossier, ignore_errors=True))

    moteur = creer_moteur(url)
    migrer(moteur)
    transactions = GestionnaireTransactions(moteur)

    fuseau = ZoneInfo(parametres.fuseau_horaire)
    horloge: Horloge = HorlogeReglable(fuseau) if parametres.horloge_reglable else HorlogeSysteme(fuseau)
    clients = ClientRepositorySql(transactions)
    vehicules = VehiculeRepositorySql(transactions)
    contrats = ContratRepositorySql(transactions)

    return Contexte(
        parametres=parametres,
        moteur=moteur,
        transactions=transactions,
        horloge=horloge,
        clients=transactionnel(ClientUseCases, ClientService(clients, contrats, horloge), transactions),
        vehicules=transactionnel(VehiculeUseCases, VehiculeService(vehicules, contrats, horloge), transactions),
        contrats=transactionnel(ContratUseCases, ContratService(contrats, clients, vehicules, horloge), transactions),
        actualisation=transactionnel(ActualisationContratsUseCase,
                                     ActualisationContratsService(contrats, vehicules, horloge), transactions),
        _a_l_arret=a_l_arret,
    )


def transactionnel(port: type[P], service: P, transactions: GestionnaireTransactions) -> P:
    """Enveloppe un cas d'usage dans un proxy transactionnel.

    :param port: l'interface (port d'entrée) que le reste de l'application utilisera ;
                 toutes ses méthodes s'exécutent dans une transaction
    :param service: l'implémentation réelle, en Python pur
    """
    if not isinstance(service, port):
        raise TypeError(f"{type(service).__name__} ne réalise pas le port {port.__name__}.")
    return cast(P, _ProxyTransactionnel(port, service, transactions))


class _ProxyTransactionnel:
    def __init__(self, port: type, service: Any, transactions: GestionnaireTransactions) -> None:
        self._methodes_du_port = frozenset(getattr(port, "__abstractmethods__", ()))
        self._service = service
        self._transactions = transactions
        self._port = port

    def __getattr__(self, nom: str) -> Any:
        if nom not in self._methodes_du_port:
            raise AttributeError(f"Le port {self._port.__name__} n'offre pas « {nom} ».")
        methode = getattr(self._service, nom)

        @functools.wraps(methode)
        def dans_une_transaction(*args: Any, **kwargs: Any) -> Any:
            with self._transactions.transaction():
                return methode(*args, **kwargs)

        return dans_une_transaction

    def __repr__(self) -> str:
        return f"<{self._port.__name__} transactionnel : {type(self._service).__name__}>"
