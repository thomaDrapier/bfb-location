"""Le client : personne physique qui loue des véhicules."""

from __future__ import annotations

import re
import uuid
from dataclasses import dataclass
from datetime import date

from bfb_location.domain.commun import DonneeInvalideException, cle_de_comparaison, obligatoire, requis


@dataclass(frozen=True)
class ClientId:
    """Identifiant technique d'un client.

    Un type dédié plutôt qu'un simple ``UUID`` : on ne peut pas passer par erreur l'identifiant
    d'un véhicule là où l'on attend celui d'un client (le vérificateur de types le signale).
    """

    valeur: uuid.UUID

    def __post_init__(self) -> None:
        requis(self.valeur, "L'identifiant du client")

    @classmethod
    def generer(cls) -> ClientId:
        return cls(uuid.uuid4())

    def __str__(self) -> str:
        return str(self.valeur)


@dataclass(frozen=True)
class NumeroPermis:
    """Numéro de permis de conduire (objet-valeur).

    Le numéro est ramené à une forme canonique (majuscules, sans espaces, points ni tirets) :
    « 12 ab 34567 » et « 12AB34567 » désignent le même permis. C'est indispensable pour que la
    règle « deux clients ne peuvent pas avoir le même numéro de permis » ne soit pas contournée
    par une simple différence de saisie.

    Le format accepté est volontairement large (5 à 20 lettres ou chiffres) car les formats
    de permis ont changé au fil du temps et diffèrent d'un pays à l'autre.
    """

    valeur: str

    _SEPARATEURS = re.compile(r"[\s.\-]")
    _FORMAT = re.compile(r"[A-Z0-9]{5,20}")

    def __post_init__(self) -> None:
        if self.valeur is None or not self.valeur.strip():
            raise DonneeInvalideException("Le numéro de permis est obligatoire.")
        canonique = self._SEPARATEURS.sub("", self.valeur).upper()
        if not self._FORMAT.fullmatch(canonique):
            raise DonneeInvalideException("Le numéro de permis doit comporter entre 5 et 20 lettres ou chiffres.")
        object.__setattr__(self, "valeur", canonique)

    def __str__(self) -> str:
        return self.valeur


@dataclass(frozen=True)
class Adresse:
    """Adresse postale d'un client (objet-valeur).

    Le sujet parle simplement d'« une adresse ». La découper en champs dès maintenant coûte
    peu et évite une reprise de données plus tard (recherche par ville, courrier, facturation…).
    """

    PAYS_PAR_DEFAUT = "France"

    rue: str
    code_postal: str
    ville: str
    pays: str | None = None

    def __post_init__(self) -> None:
        object.__setattr__(self, "rue", obligatoire(self.rue, "La rue de l'adresse", 255))
        object.__setattr__(self, "code_postal", obligatoire(self.code_postal, "Le code postal", 10))
        object.__setattr__(self, "ville", obligatoire(self.ville, "La ville", 100))
        pays = self.PAYS_PAR_DEFAUT if self.pays is None or not self.pays.strip() else obligatoire(self.pays, "Le pays", 100)
        object.__setattr__(self, "pays", pays)


def age_au(date_naissance: date, jour: date) -> int:
    """Âge en années révolues au jour donné."""
    anniversaire_pas_encore_passe = (jour.month, jour.day) < (date_naissance.month, date_naissance.day)
    return jour.year - date_naissance.year - (1 if anniversaire_pas_encore_passe else 0)


class Client:
    """Un client (agrégat du domaine).

    La classe protège elle-même ses invariants : il est impossible de créer un client
    incohérent (sans nom, né dans le futur, mineur…), quel que soit l'appelant.

    Les règles d'unicité (identité, numéro de permis) ne peuvent pas être vérifiées ici car
    elles concernent *l'ensemble* des clients : elles sont contrôlées par le cas d'usage,
    qui interroge le référentiel, et garanties en dernier ressort par la base de données.

    On ne construit pas un client directement : on utilise ``Client.creer`` (nouveau client,
    tout est vérifié) ou ``Client.reconstituer`` (client déjà enregistré, relu depuis la base).
    """

    AGE_MINIMUM = 18
    """Règle proposée : il faut être majeur pour signer un contrat de location."""

    def __init__(self, id: ClientId, nom: str, prenom: str, date_naissance: date,
                 numero_permis: NumeroPermis, adresse: Adresse) -> None:
        self._id = requis(id, "L'identifiant du client")
        self._nom = nom
        self._prenom = prenom
        self._date_naissance = date_naissance
        self._numero_permis = numero_permis
        self._adresse = adresse

    @classmethod
    def creer(cls, nom: str | None, prenom: str | None, date_naissance: date | None,
              numero_permis: NumeroPermis | None, adresse: Adresse | None, aujourdhui: date) -> Client:
        """Crée un nouveau client. ``aujourdhui`` sert à vérifier l'âge."""
        valeurs = cls._valider(nom, prenom, date_naissance, numero_permis, adresse, aujourdhui)
        return cls(ClientId.generer(), *valeurs)

    @classmethod
    def reconstituer(cls, id: ClientId, nom: str, prenom: str, date_naissance: date,
                     numero_permis: NumeroPermis, adresse: Adresse) -> Client:
        """Reconstruit un client déjà enregistré (appelé par l'adaptateur de persistance).
        On ne revérifie pas l'âge : il a été contrôlé le jour de la création."""
        return cls(id, nom, prenom, date_naissance, numero_permis, adresse)

    def modifier(self, nom: str | None, prenom: str | None, date_naissance: date | None,
                 numero_permis: NumeroPermis | None, adresse: Adresse | None, aujourdhui: date) -> None:
        """Met à jour les informations du client en appliquant les mêmes contrôles qu'à la création."""
        # Toutes les vérifications passent AVANT la moindre modification : pas d'objet à moitié mis à jour.
        (self._nom, self._prenom, self._date_naissance,
         self._numero_permis, self._adresse) = self._valider(nom, prenom, date_naissance, numero_permis,
                                                             adresse, aujourdhui)

    @classmethod
    def _valider(cls, nom: str | None, prenom: str | None, date_naissance: date | None,
                 numero_permis: NumeroPermis | None, adresse: Adresse | None,
                 aujourdhui: date) -> tuple[str, str, date, NumeroPermis, Adresse]:
        nom_propre = obligatoire(nom, "Le nom", 100)
        prenom_propre = obligatoire(prenom, "Le prénom", 100)
        naissance = requis(date_naissance, "La date de naissance")
        permis = requis(numero_permis, "Le numéro de permis")
        adresse_valide = requis(adresse, "L'adresse")
        if naissance > aujourdhui:
            raise DonneeInvalideException("La date de naissance ne peut pas être dans le futur.")
        if age_au(naissance, aujourdhui) < cls.AGE_MINIMUM:
            raise DonneeInvalideException(f"Le client doit avoir au moins {cls.AGE_MINIMUM} ans.",
                                          code="CLIENT_MINEUR")
        return nom_propre, prenom_propre, naissance, permis, adresse_valide

    # ------------------------------------------------------------------ lecture

    @property
    def id(self) -> ClientId:
        return self._id

    @property
    def nom(self) -> str:
        return self._nom

    @property
    def prenom(self) -> str:
        return self._prenom

    @property
    def date_naissance(self) -> date:
        return self._date_naissance

    @property
    def numero_permis(self) -> NumeroPermis:
        return self._numero_permis

    @property
    def adresse(self) -> Adresse:
        return self._adresse

    @property
    def nom_normalise(self) -> str:
        """Nom sous forme comparable (sans casse ni accents), utilisé par la règle d'unicité."""
        return cle_de_comparaison(self._nom)

    @property
    def prenom_normalise(self) -> str:
        """Prénom sous forme comparable (sans casse ni accents), utilisé par la règle d'unicité."""
        return cle_de_comparaison(self._prenom)

    def __eq__(self, autre: object) -> bool:
        """Deux objets Client représentent le même client s'ils ont le même identifiant."""
        return isinstance(autre, Client) and self._id == autre._id

    def __hash__(self) -> int:
        return hash(self._id)

    def __repr__(self) -> str:
        return f"Client[{self._id}, {self._prenom} {self._nom}]"
