"""Connexion à la base de données et gestion des transactions."""

from __future__ import annotations

from collections.abc import Iterator
from contextlib import contextmanager
from contextvars import ContextVar
from pathlib import Path
from typing import Any

from sqlalchemy import Engine, create_engine, event, make_url
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session, sessionmaker
from sqlalchemy.orm.exc import StaleDataError

from bfb_location.infrastructure.erreurs_donnees import ConflitDeDonnees, ModificationConcurrente

ATTENTE_VERROU_SECONDES = 30
"""Durée maximale d'attente du verrou d'écriture SQLite avant d'abandonner."""


def creer_moteur(url: str) -> Engine:
    """Crée la connexion à la base.

    Avec SQLite (choix par défaut, aucune installation), trois réglages sont indispensables :

    - ``PRAGMA foreign_keys = ON`` : SQLite ne vérifie les clés étrangères que si on le lui demande ;
    - chaque transaction commence par ``BEGIN IMMEDIATE`` : elle prend tout de suite le verrou
      d'écriture de la base. SQLite ne connaît pas ``SELECT … FOR UPDATE`` : c'est ainsi que deux
      réservations simultanées du même véhicule passent l'une après l'autre, jamais en même temps ;
    - une attente de 30 s maximum quand une autre transaction tient ce verrou.

    Avec PostgreSQL, aucun de ces réglages n'est nécessaire : le verrou de ligne est posé par
    ``SELECT … FOR UPDATE`` dans le référentiel des véhicules.
    """
    adresse = make_url(url)
    if adresse.get_backend_name() != "sqlite":
        return create_engine(url, pool_pre_ping=True)

    if adresse.database and adresse.database != ":memory:":
        Path(adresse.database).parent.mkdir(parents=True, exist_ok=True)
    moteur = create_engine(url, connect_args={"check_same_thread": False, "timeout": ATTENTE_VERROU_SECONDES})

    @event.listens_for(moteur, "connect")
    def _a_la_connexion(connexion_brute: Any, _: Any) -> None:
        # Le pilote sqlite3 ouvre lui-même ses transactions, et trop tard : on reprend la main.
        connexion_brute.isolation_level = None
        curseur = connexion_brute.cursor()
        curseur.execute("PRAGMA foreign_keys = ON")
        curseur.close()

    @event.listens_for(moteur, "begin")
    def _au_debut_de_transaction(connexion: Any) -> None:
        connexion.exec_driver_sql("BEGIN IMMEDIATE")

    return moteur


class GestionnaireTransactions:
    """Ouvre une transaction (une session SQLAlchemy) par cas d'usage, et la rend accessible aux référentiels.

    - La transaction est **validée** si le cas d'usage se termine normalement, **annulée en
      entier** s'il lève une exception : un cas d'usage est « tout ou rien ».
    - Les erreurs de la base sont traduites en erreurs neutres (``ConflitDeDonnees``,
      ``ModificationConcurrente``) que l'API sait présenter, sans connaître SQLAlchemy.
    - Une transaction déjà ouverte est réutilisée (un cas d'usage qui en appelle un autre
      reste dans la même transaction).
    """

    def __init__(self, moteur: Engine) -> None:
        self._fabrique = sessionmaker(moteur, expire_on_commit=False)
        event.listen(self._fabrique, "loaded_as_persistent", _retenir)
        self._courante: ContextVar[Session | None] = ContextVar(f"bfb_session_{id(self)}", default=None)

    def session(self) -> Session:
        """La session de la transaction en cours."""
        session = self._courante.get()
        if session is None:
            raise RuntimeError("Aucune transaction en cours : les référentiels s'utilisent depuis un cas d'usage.")
        return session

    @contextmanager
    def transaction(self) -> Iterator[Session]:
        existante = self._courante.get()
        if existante is not None:
            yield existante
            return
        session = self._fabrique()
        jeton = self._courante.set(session)
        try:
            yield session
            session.commit()
        except IntegrityError as erreur:
            session.rollback()
            raise ConflitDeDonnees(str(erreur.orig)) from erreur
        except StaleDataError as erreur:
            session.rollback()
            raise ModificationConcurrente(str(erreur)) from erreur
        except BaseException:
            session.rollback()
            raise
        finally:
            self._courante.reset(jeton)
            session.close()


def _retenir(session: Session, ligne: object) -> None:
    """Garde chaque ligne lue jusqu'à la fin de la transaction.

    La session SQLAlchemy ne retient que faiblement les lignes qu'elle a chargées. Or les
    référentiels convertissent aussitôt une ligne en objet du domaine et la lâchent : sans cette
    retenue, ``enregistrer`` relirait la ligne et prendrait la version la plus récente, et le
    verrou optimiste ne détecterait jamais une écriture concurrente survenue entre la lecture et
    l'écriture. Retenue, la ligne garde la version lue au départ, qui sert de témoin.
    """
    session.info.setdefault("lignes_lues", []).append(ligne)
