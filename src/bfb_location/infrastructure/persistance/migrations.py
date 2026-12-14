"""Création et évolution du schéma de la base, à partir de scripts SQL versionnés.

Les scripts sont rangés dans le dossier ``scripts`` et nommés ``V<numéro>__<description>.sql``.
Au démarrage, ceux qui n'ont pas encore été appliqués le sont, dans l'ordre, et notés dans la
table ``historique_schema``. Le schéma est ainsi écrit en SQL, versionné avec le code, et
porte les contraintes métier (unicité, ``CHECK``) : il n'est pas déduit des classes Python.

Toute évolution du schéma passe par un nouveau script (``V2__…sql``) : on ne modifie jamais
un script déjà appliqué.
"""

from __future__ import annotations

import logging
import re
from datetime import datetime, timezone
from pathlib import Path

from sqlalchemy import Connection, Engine, inspect, text

from bfb_location.infrastructure.persistance.lignes import Base

DOSSIER_SCRIPTS = Path(__file__).parent / "scripts"
_NOM_SCRIPT = re.compile(r"V(\d+)__(\w+)\.sql")

journal = logging.getLogger(__name__)


def migrer(moteur: Engine) -> list[int]:
    """Applique les scripts manquants et renvoie les numéros de version appliqués.

    Tout se fait dans une seule transaction : si un script échoue, la base reste inchangée.
    """
    appliquees: list[int] = []
    with moteur.begin() as connexion:
        connexion.exec_driver_sql(
            "CREATE TABLE IF NOT EXISTS historique_schema ("
            " version INTEGER NOT NULL PRIMARY KEY,"
            " description VARCHAR(200) NOT NULL,"
            " appliquee_le VARCHAR(40) NOT NULL)")
        deja_appliquees = set(connexion.execute(text("SELECT version FROM historique_schema")).scalars())
        for version, description, chemin in scripts():
            if version in deja_appliquees:
                continue
            _executer(connexion, chemin.read_text(encoding="utf-8"))
            connexion.execute(
                text("INSERT INTO historique_schema (version, description, appliquee_le) VALUES (:v, :d, :le)"),
                {"v": version, "d": description, "le": datetime.now(timezone.utc).isoformat()})
            journal.info("Schéma de la base : script V%s (%s) appliqué.", version, description)
            appliquees.append(version)
    verifier_schema(moteur)
    return appliquees


def scripts() -> list[tuple[int, str, Path]]:
    """Les scripts de migration, triés par numéro de version."""
    trouves = []
    for chemin in DOSSIER_SCRIPTS.glob("V*__*.sql"):
        correspondance = _NOM_SCRIPT.fullmatch(chemin.name)
        if correspondance is None:
            raise ValueError(f"Nom de script de migration invalide : {chemin.name}")
        trouves.append((int(correspondance.group(1)), correspondance.group(2), chemin))
    return sorted(trouves)


def _executer(connexion: Connection, script: str) -> None:
    sans_commentaires = "\n".join(ligne for ligne in script.splitlines() if not ligne.lstrip().startswith("--"))
    for instruction in sans_commentaires.split(";"):
        if instruction.strip():
            connexion.exec_driver_sql(instruction)


def verifier_schema(moteur: Engine) -> None:
    """Vérifie que les classes SQLAlchemy correspondent bien aux tables créées par les scripts.

    SQLAlchemy ne crée ni ne modifie jamais les tables : il se contente de vérifier, au démarrage,
    que chaque colonne qu'il s'attend à trouver existe. Un écart est signalé immédiatement,
    plutôt qu'au premier accès à la donnée.
    """
    inspecteur = inspect(moteur)
    for table in Base.metadata.sorted_tables:
        if not inspecteur.has_table(table.name):
            raise RuntimeError(f"Schéma incomplet : la table « {table.name} » n'existe pas.")
        colonnes_en_base = {colonne["name"] for colonne in inspecteur.get_columns(table.name)}
        manquantes = sorted(set(table.columns.keys()) - colonnes_en_base)
        if manquantes:
            raise RuntimeError(f"Schéma incomplet : colonnes absentes de la table « {table.name} » : {manquantes}.")
