"""Éléments partagés par tout le domaine : les erreurs métier et le nettoyage des textes saisis."""

from __future__ import annotations

import re
import unicodedata
from typing import TypeVar

T = TypeVar("T")

# ---------------------------------------------------------------------------------------- erreurs métier


class DomaineException(Exception):
    """Racine de toutes les erreurs métier.

    Le domaine ne connaît pas HTTP : il signale seulement *quel type* de problème il a rencontré
    (donnée invalide, ressource introuvable, conflit, règle violée). C'est l'adaptateur web qui
    traduira chaque type en code de statut HTTP.

    Le ``code`` est un identifiant stable (ex. ``VEHICULE_EN_PANNE``) destiné aux programmes
    appelants ; le message, lui, est destiné aux humains.

    La liste des sous-classes est fermée : n'en ajoutez pas sans décider de son code HTTP dans
    ``infrastructure/web/erreurs.py`` (un test vérifie que chacune y est traitée).
    """

    def __init__(self, code: str, message: str) -> None:
        super().__init__(message)
        self.code = code
        self.message = message


class DonneeInvalideException(DomaineException):
    """Une donnée fournie ne respecte pas un invariant du modèle (champ vide, date incohérente…)."""

    def __init__(self, message: str, code: str = "DONNEE_INVALIDE") -> None:
        super().__init__(code, message)


class IntrouvableException(DomaineException):
    """La ressource demandée (client, véhicule, contrat) n'existe pas."""


class ConflitException(DomaineException):
    """La demande entre en conflit avec une donnée déjà présente :
    doublon (client, permis, immatriculation) ou véhicule déjà loué sur la période."""


class RegleMetierException(DomaineException):
    """La demande est bien formée mais une règle métier l'interdit dans l'état actuel :
    louer un véhicule en panne, annuler un contrat déjà démarré, etc."""


# ---------------------------------------------------------------------------------------- textes

_ESPACES = re.compile(r"\s+")
_NI_LETTRE_NI_CHIFFRE = re.compile(r"[\W_]+")


def obligatoire(valeur: str | None, champ: str, longueur_max: int) -> str:
    """Contrôle un texte obligatoire et le renvoie « propre » :
    sans espaces autour, et sans espaces multiples à l'intérieur.

    :param champ: nom du champ tel qu'il apparaîtra dans le message d'erreur (ex. « Le nom »)
    """
    if valeur is None or not valeur.strip():
        raise DonneeInvalideException(f"{champ} est obligatoire.")
    propre = _ESPACES.sub(" ", valeur.strip())
    if len(propre) > longueur_max:
        raise DonneeInvalideException(f"{champ} ne doit pas dépasser {longueur_max} caractères.")
    return propre


def cle_de_comparaison(valeur: str) -> str:
    """Transforme un texte en clé de comparaison : minuscules, sans accents, sans ponctuation.

    Sert à détecter les doublons malgré les différences de saisie :
    « Hélène DUPONT-MARTIN » et « helene dupont martin » donnent la même clé.
    """
    decompose = unicodedata.normalize("NFD", valeur)
    sans_accents = "".join(c for c in decompose if not unicodedata.category(c).startswith("M"))
    return _NI_LETTRE_NI_CHIFFRE.sub(" ", sans_accents).strip().lower()


def requis(valeur: T | None, champ: str) -> T:
    """Contrôle qu'une valeur obligatoire (date, identifiant, objet-valeur…) est bien renseignée."""
    if valeur is None:
        raise DonneeInvalideException(f"{champ} est obligatoire.")
    return valeur
