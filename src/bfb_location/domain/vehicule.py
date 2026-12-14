"""Le véhicule : un élément du parc de location."""

from __future__ import annotations

import re
import uuid
from dataclasses import dataclass
from datetime import date
from enum import StrEnum

from bfb_location.domain.commun import DonneeInvalideException, RegleMetierException, obligatoire, requis


@dataclass(frozen=True)
class VehiculeId:
    """Identifiant technique d'un véhicule (type dédié : impossible de le confondre avec un identifiant de client)."""

    valeur: uuid.UUID

    def __post_init__(self) -> None:
        requis(self.valeur, "L'identifiant du véhicule")

    @classmethod
    def generer(cls) -> VehiculeId:
        return cls(uuid.uuid4())

    def __str__(self) -> str:
        return str(self.valeur)


@dataclass(frozen=True)
class Immatriculation:
    """Numéro d'immatriculation (objet-valeur), clé d'unicité métier d'un véhicule.

    Le numéro est ramené à une forme canonique pour que « ab 123 cd », « AB123CD » et
    « AB-123-CD » soient reconnus comme une seule et même plaque. Les plaques au format
    français actuel (SIV) sont réécrites avec leurs tirets ; les autres formats (anciennes
    plaques, plaques étrangères) sont acceptés tels quels, sans séparateurs.
    """

    valeur: str

    _SEPARATEURS = re.compile(r"[\s.\-]")
    _FORMAT = re.compile(r"[A-Z0-9]{2,12}")
    _FORMAT_SIV = re.compile(r"([A-Z]{2})([0-9]{3})([A-Z]{2})")

    def __post_init__(self) -> None:
        if self.valeur is None or not self.valeur.strip():
            raise DonneeInvalideException("Le numéro d'immatriculation est obligatoire.")
        compact = self._SEPARATEURS.sub("", self.valeur).upper()
        if not self._FORMAT.fullmatch(compact):
            raise DonneeInvalideException("Le numéro d'immatriculation doit comporter entre 2 et 12 lettres ou chiffres.")
        # Plaque française actuelle (2 lettres, 3 chiffres, 2 lettres) : on remet les tirets.
        siv = self._FORMAT_SIV.fullmatch(compact)
        object.__setattr__(self, "valeur", "-".join(siv.groups()) if siv else compact)

    def __str__(self) -> str:
        return self.valeur


class Motorisation(StrEnum):
    """Type de motorisation d'un véhicule.

    Une liste fermée plutôt qu'un texte libre : pas de fautes de frappe, et un filtrage fiable
    (ex. « tous les véhicules électriques »). Ajouter une motorisation = ajouter une ligne ici.
    """

    ESSENCE = "ESSENCE"
    DIESEL = "DIESEL"
    HYBRIDE = "HYBRIDE"
    ELECTRIQUE = "ELECTRIQUE"
    GPL = "GPL"


class EtatVehicule(StrEnum):
    """État d'un véhicule du parc.

    ::

        DISPONIBLE ──(un contrat démarre)──▶ EN_LOCATION
        EN_LOCATION ──(le véhicule est rendu)──▶ DISPONIBLE
        DISPONIBLE ou EN_LOCATION ──(panne déclarée)──▶ EN_PANNE
        EN_PANNE ──(remise en service)──▶ DISPONIBLE
    """

    DISPONIBLE = "DISPONIBLE"
    """Au parc, prêt à partir."""
    EN_LOCATION = "EN_LOCATION"
    """Entre les mains d'un client (un contrat est en cours ou en retard)."""
    EN_PANNE = "EN_PANNE"
    """Immobilisé : ne peut pas être loué tant qu'il n'est pas remis en service."""


class Vehicule:
    """Un véhicule du parc de location (agrégat du domaine).

    L'état n'est jamais modifié « à la main » : il n'existe pas de ``etat = …`` public. Il ne
    change que par des actions métier nommées (``declarer_en_panne()``, ``partir_en_location()``…),
    et chacune vérifie que la transition est autorisée. Le véhicule ne peut donc jamais se
    retrouver dans un état impossible.

    On ne construit pas un véhicule directement : on utilise ``Vehicule.creer`` ou ``Vehicule.reconstituer``.
    """

    def __init__(self, id: VehiculeId, marque: str, modele: str, motorisation: Motorisation, couleur: str,
                 immatriculation: Immatriculation, date_acquisition: date, etat: EtatVehicule) -> None:
        self._id = requis(id, "L'identifiant du véhicule")
        self._marque = marque
        self._modele = modele
        self._motorisation = motorisation
        self._couleur = couleur
        self._immatriculation = immatriculation
        self._date_acquisition = date_acquisition
        self._etat = etat

    @classmethod
    def creer(cls, marque: str | None, modele: str | None, motorisation: Motorisation | None, couleur: str | None,
              immatriculation: Immatriculation | None, date_acquisition: date | None, aujourdhui: date) -> Vehicule:
        """Fait entrer un nouveau véhicule dans le parc : il est immédiatement disponible."""
        valeurs = cls._valider(marque, modele, motorisation, couleur, immatriculation, date_acquisition, aujourdhui)
        return cls(VehiculeId.generer(), *valeurs, etat=EtatVehicule.DISPONIBLE)

    @classmethod
    def reconstituer(cls, id: VehiculeId, marque: str, modele: str, motorisation: Motorisation, couleur: str,
                     immatriculation: Immatriculation, date_acquisition: date, etat: EtatVehicule) -> Vehicule:
        """Reconstruit un véhicule déjà enregistré (appelé par l'adaptateur de persistance)."""
        return cls(id, marque, modele, motorisation, couleur, immatriculation, date_acquisition, etat)

    def modifier(self, marque: str | None, modele: str | None, motorisation: Motorisation | None,
                 couleur: str | None, immatriculation: Immatriculation | None, date_acquisition: date | None,
                 aujourdhui: date) -> None:
        """Met à jour la fiche du véhicule. L'état, lui, ne se modifie que par les actions métier."""
        (self._marque, self._modele, self._motorisation, self._couleur,
         self._immatriculation, self._date_acquisition) = self._valider(
            marque, modele, motorisation, couleur, immatriculation, date_acquisition, aujourdhui)

    @staticmethod
    def _valider(marque: str | None, modele: str | None, motorisation: Motorisation | None, couleur: str | None,
                 immatriculation: Immatriculation | None, date_acquisition: date | None,
                 aujourdhui: date) -> tuple[str, str, Motorisation, str, Immatriculation, date]:
        marque_propre = obligatoire(marque, "La marque", 100)
        modele_propre = obligatoire(modele, "Le modèle", 100)
        couleur_propre = obligatoire(couleur, "La couleur", 50)
        motorisation_valide = requis(motorisation, "La motorisation")
        plaque = requis(immatriculation, "Le numéro d'immatriculation")
        acquisition = requis(date_acquisition, "La date d'acquisition")
        if acquisition > aujourdhui:
            raise DonneeInvalideException("La date d'acquisition ne peut pas être dans le futur.")
        return marque_propre, modele_propre, motorisation_valide, couleur_propre, plaque, acquisition

    # ------------------------------------------------------------------ actions métier

    def declarer_en_panne(self) -> None:
        """Le véhicule tombe en panne : il n'est plus louable, qu'il soit au parc ou chez un client."""
        if self._etat is EtatVehicule.EN_PANNE:
            raise RegleMetierException("VEHICULE_DEJA_EN_PANNE",
                                       f"Le véhicule {self._immatriculation} est déjà déclaré en panne.")
        self._etat = EtatVehicule.EN_PANNE

    def remettre_en_service(self) -> None:
        """Le véhicule est réparé : il redevient disponible."""
        if self._etat is not EtatVehicule.EN_PANNE:
            raise RegleMetierException(
                "VEHICULE_PAS_EN_PANNE",
                f"Le véhicule {self._immatriculation} n'est pas en panne : il n'y a rien à remettre en service.")
        self._etat = EtatVehicule.DISPONIBLE

    def partir_en_location(self) -> None:
        """Un contrat démarre : le véhicule quitte le parc."""
        if self._etat is not EtatVehicule.DISPONIBLE:
            raise RegleMetierException(
                "VEHICULE_INDISPONIBLE",
                f"Le véhicule {self._immatriculation} n'est pas disponible (état : {self._etat}).")
        self._etat = EtatVehicule.EN_LOCATION

    def revenir_de_location(self) -> None:
        """Le client rend le véhicule : il revient au parc."""
        if self._etat is not EtatVehicule.EN_LOCATION:
            raise RegleMetierException(
                "VEHICULE_PAS_EN_LOCATION",
                f"Le véhicule {self._immatriculation} n'est pas en location (état : {self._etat}).")
        self._etat = EtatVehicule.DISPONIBLE

    # ------------------------------------------------------------------ lecture

    @property
    def est_disponible(self) -> bool:
        return self._etat is EtatVehicule.DISPONIBLE

    @property
    def est_en_location(self) -> bool:
        return self._etat is EtatVehicule.EN_LOCATION

    @property
    def est_en_panne(self) -> bool:
        return self._etat is EtatVehicule.EN_PANNE

    @property
    def id(self) -> VehiculeId:
        return self._id

    @property
    def marque(self) -> str:
        return self._marque

    @property
    def modele(self) -> str:
        return self._modele

    @property
    def motorisation(self) -> Motorisation:
        return self._motorisation

    @property
    def couleur(self) -> str:
        return self._couleur

    @property
    def immatriculation(self) -> Immatriculation:
        return self._immatriculation

    @property
    def date_acquisition(self) -> date:
        return self._date_acquisition

    @property
    def etat(self) -> EtatVehicule:
        return self._etat

    def __eq__(self, autre: object) -> bool:
        """Deux objets Vehicule représentent le même véhicule s'ils ont le même identifiant."""
        return isinstance(autre, Vehicule) and self._id == autre._id

    def __hash__(self) -> int:
        return hash(self._id)

    def __repr__(self) -> str:
        return f"Vehicule[{self._id}, {self._immatriculation}, {self._etat}]"
