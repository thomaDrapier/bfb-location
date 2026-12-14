"""L'image des tables telles qu'elles sont rangées en base (classes SQLAlchemy).

Ces classes sont volontairement distinctes du domaine (``Client``, ``Vehicule``, ``Contrat``) :
les détails de stockage restent ici, dans l'adaptateur. Si le schéma change, le métier n'est
pas touché ; si le métier change, on adapte la traduction dans ``depots.py``.

Elles ne servent qu'à lire et écrire : les tables sont créées par les scripts SQL du dossier
``scripts``, jamais à partir de ces classes.

Le client et le véhicule d'un contrat sont référencés par leur identifiant (colonnes
``client_id`` et ``vehicule_id``, protégées par des clés étrangères en base) plutôt que par des
relations SQLAlchemy : on retrouve en base la même indépendance entre agrégats que dans le domaine.

La colonne ``version`` est gérée par SQLAlchemy (verrou optimiste) : chaque mise à jour vérifie
que la ligne n'a pas changé depuis sa lecture, et incrémente le numéro.
"""

from __future__ import annotations

from datetime import date

from sqlalchemy import Date, Integer, String
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column


class Base(DeclarativeBase):
    pass


class ClientLigne(Base):
    __tablename__ = "client"

    id: Mapped[str] = mapped_column(String(36), primary_key=True)
    version: Mapped[int] = mapped_column(Integer)
    nom: Mapped[str] = mapped_column(String(100))
    prenom: Mapped[str] = mapped_column(String(100))
    nom_normalise: Mapped[str] = mapped_column(String(100))
    """Nom sans casse ni accents : sert à la contrainte d'unicité (nom, prénom, date de naissance)."""
    prenom_normalise: Mapped[str] = mapped_column(String(100))
    date_naissance: Mapped[date] = mapped_column(Date)
    numero_permis: Mapped[str] = mapped_column(String(20))
    adresse_rue: Mapped[str] = mapped_column(String(255))
    adresse_code_postal: Mapped[str] = mapped_column(String(10))
    adresse_ville: Mapped[str] = mapped_column(String(100))
    adresse_pays: Mapped[str] = mapped_column(String(100))

    __mapper_args__ = {"version_id_col": version}


class VehiculeLigne(Base):
    __tablename__ = "vehicule"

    id: Mapped[str] = mapped_column(String(36), primary_key=True)
    version: Mapped[int] = mapped_column(Integer)
    marque: Mapped[str] = mapped_column(String(100))
    modele: Mapped[str] = mapped_column(String(100))
    motorisation: Mapped[str] = mapped_column(String(20))
    """Les énumérations sont stockées en toutes lettres : la base reste lisible."""
    couleur: Mapped[str] = mapped_column(String(50))
    immatriculation: Mapped[str] = mapped_column(String(15))
    date_acquisition: Mapped[date] = mapped_column(Date)
    etat: Mapped[str] = mapped_column(String(20))

    __mapper_args__ = {"version_id_col": version}


class ContratLigne(Base):
    __tablename__ = "contrat"

    id: Mapped[str] = mapped_column(String(36), primary_key=True)
    version: Mapped[int] = mapped_column(Integer)
    client_id: Mapped[str] = mapped_column(String(36))
    vehicule_id: Mapped[str] = mapped_column(String(36))
    date_debut: Mapped[date] = mapped_column(Date)
    date_fin: Mapped[date] = mapped_column(Date)
    etat: Mapped[str] = mapped_column(String(20))
    date_retour_effective: Mapped[date | None] = mapped_column(Date)
    motif_cloture: Mapped[str | None] = mapped_column(String(255))

    __mapper_args__ = {"version_id_col": version}
