"""Traduit toutes les erreurs en réponses HTTP homogènes, au format standard « Problem Details » (RFC 9457) ::

    {
      "title":  "Conflit",
      "status": 409,
      "detail": "Un véhicule immatriculé AB-123-CD existe déjà.",
      "instance": "/api/v1/vehicules",
      "code":   "IMMATRICULATION_DEJA_UTILISEE"
    }

C'est le seul endroit de l'application qui fait le lien entre une erreur métier et un code de
statut HTTP. Le domaine, lui, ignore tout de HTTP.

Les fonctions de traduction sont pures (elles renvoient un ``Probleme``) : on les teste sans
démarrer le serveur. ``installer`` les branche sur l'application FastAPI.
"""

from __future__ import annotations

import logging
from collections.abc import Sequence
from dataclasses import dataclass, field
from http import HTTPStatus
from typing import Any

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic.alias_generators import to_camel
from starlette.exceptions import HTTPException as StarletteHTTPException

from bfb_location.domain.commun import (
    ConflitException,
    DomaineException,
    DonneeInvalideException,
    IntrouvableException,
    RegleMetierException,
)
from bfb_location.infrastructure.erreurs_donnees import ConflitDeDonnees, ModificationConcurrente
from bfb_location.infrastructure.web.dto import ERREURS_DE_SAISIE

journal = logging.getLogger(__name__)

TYPE_MEDIA = "application/problem+json"


@dataclass(frozen=True)
class Probleme:
    """Une réponse d'erreur au format « Problem Details »."""

    statut: int
    titre: str
    code: str
    detail: str
    proprietes: dict[str, Any] = field(default_factory=dict)

    def en_reponse(self, instance: str) -> JSONResponse:
        corps = {"type": "about:blank", "title": self.titre, "status": self.statut, "detail": self.detail,
                 "instance": instance, "code": self.code, **self.proprietes}
        return JSONResponse(corps, status_code=self.statut, media_type=TYPE_MEDIA)


# ---------------------------------------------------------------------------------------- erreurs métier

def erreur_metier(erreur: DomaineException) -> Probleme:
    """Les erreurs levées par le domaine et les cas d'usage.

    La liste des familles d'erreurs métier est fermée. Si l'on en ajoute une sans lui attribuer
    ici de code HTTP, ``tests/infrastructure/test_gestionnaire_erreurs.py`` échoue.
    """
    match erreur:
        case DonneeInvalideException():
            return Probleme(400, "Donnée invalide", erreur.code, erreur.message)
        case IntrouvableException():
            return Probleme(404, "Ressource introuvable", erreur.code, erreur.message)
        case ConflitException():
            return Probleme(409, "Conflit", erreur.code, erreur.message)
        case RegleMetierException():
            # 422 « Unprocessable Content » : requête comprise, mais refusée par une règle métier.
            return Probleme(422, "Règle métier non respectée", erreur.code, erreur.message)
        case _:
            raise TypeError(f"Aucun code HTTP n'est prévu pour l'erreur métier {type(erreur).__name__}.")


# ---------------------------------------------------------------------------------------- garde-fous de la base

def contrainte_violee(erreur: ConflitDeDonnees) -> Probleme:
    """Une contrainte de la base (unicité, clé étrangère) a refusé l'écriture. Cela n'arrive que si
    deux demandes concurrentes ont passé en même temps les contrôles applicatifs : la base a tranché."""
    journal.warning("Écriture refusée par une contrainte de la base : %s", erreur)
    return Probleme(409, "Conflit", "CONFLIT_DE_DONNEES",
                    "L'opération entre en conflit avec des données existantes (doublon ou élément encore référencé).")


def modification_concurrente(erreur: ModificationConcurrente) -> Probleme:
    """Deux opérations ont voulu modifier la même donnée au même moment : une seule a gagné."""
    journal.warning("Modification concurrente détectée : %s", erreur)
    return Probleme(409, "Conflit", "MODIFICATION_CONCURRENTE",
                    "La donnée a été modifiée par une autre opération au même moment. Merci de réessayer.")


# ---------------------------------------------------------------------------------------- requêtes mal formées

def requete_invalide(erreurs: Sequence[Any]) -> Probleme:
    """La requête ne passe pas la validation de FastAPI. Trois cas :

    - un paramètre d'URL est absent ou mal formé (identifiant qui n'est pas un UUID, date ou état inconnus…) ;
    - le corps est absent ou illisible : JSON cassé, date impossible, valeur d'énumération inconnue… ;
    - le corps est lisible mais des champs sont vides ou trop longs : on renvoie d'un coup la
      liste de *tous* les champs en erreur, pour le confort de l'appelant.
    """
    parametres = [e for e in erreurs if e["loc"] and e["loc"][0] in ("path", "query", "header", "cookie")]
    if parametres:
        premiere = parametres[0]
        nom = premiere["loc"][-1]
        if premiere["type"] == "missing":
            return Probleme(400, "Donnée invalide", "PARAMETRE_MANQUANT", f"Le paramètre « {nom} » est obligatoire.")
        return Probleme(400, "Donnée invalide", "PARAMETRE_INVALIDE",
                        f"Le paramètre « {nom} » a une valeur invalide : « {premiere.get('input')} ».")

    if any(e["type"] not in ERREURS_DE_SAISIE for e in erreurs):
        return Probleme(400, "Donnée invalide", "REQUETE_ILLISIBLE",
                        "Le corps de la requête est absent ou illisible : vérifiez le JSON, le format des dates "
                        "(AAAA-MM-JJ), les identifiants et les valeurs des listes fermées.")

    champs = [{"champ": _chemin_json(e["loc"][1:]), "message": e["msg"]} for e in erreurs]
    return Probleme(400, "Donnée invalide", "REQUETE_INVALIDE",
                    f"La requête contient {len(champs)} champ(s) invalide(s).", {"champs": champs})


def _chemin_json(chemin: Sequence[Any]) -> str:
    """« adresse.ville », « dateNaissance » : le nom des champs tel qu'il apparaît dans le JSON."""
    return ".".join(to_camel(partie) if isinstance(partie, str) and "_" in partie else str(partie)
                    for partie in chemin)


def erreur_http(statut: int) -> Probleme:
    """Adresse inconnue, méthode non autorisée… : les erreurs produites par le routage lui-même."""
    if statut == 404:
        return Probleme(404, "Ressource introuvable", "ADRESSE_INCONNUE", "Aucune ressource ne correspond à cette adresse.")
    if statut == 405:
        return Probleme(405, "Méthode non autorisée", "METHODE_NON_AUTORISEE",
                        "Cette méthode HTTP n'est pas acceptée à cette adresse.")
    return Probleme(statut, HTTPStatus(statut).phrase, "ERREUR_HTTP", HTTPStatus(statut).description)


# ---------------------------------------------------------------------------------------- tout le reste

def erreur_inattendue(erreur: Exception) -> Probleme:
    """Filet de sécurité : une erreur que personne n'avait prévue. On l'écrit en détail dans le
    journal du serveur, mais on ne renvoie au client qu'un message neutre (aucune fuite technique)."""
    journal.error("Erreur inattendue", exc_info=erreur)
    return Probleme(500, "Erreur interne", "ERREUR_INTERNE",
                    "Une erreur inattendue s'est produite. Elle a été enregistrée dans le journal du serveur.")


# ---------------------------------------------------------------------------------------- branchement

def installer(application: FastAPI) -> None:
    """Branche les traductions ci-dessus sur l'application."""

    async def _metier(requete: Request, erreur: Exception) -> JSONResponse:
        assert isinstance(erreur, DomaineException)
        return erreur_metier(erreur).en_reponse(requete.url.path)

    async def _contrainte(requete: Request, erreur: Exception) -> JSONResponse:
        assert isinstance(erreur, ConflitDeDonnees)
        return contrainte_violee(erreur).en_reponse(requete.url.path)

    async def _concurrence(requete: Request, erreur: Exception) -> JSONResponse:
        assert isinstance(erreur, ModificationConcurrente)
        return modification_concurrente(erreur).en_reponse(requete.url.path)

    async def _validation(requete: Request, erreur: Exception) -> JSONResponse:
        assert isinstance(erreur, RequestValidationError)
        return requete_invalide(erreur.errors()).en_reponse(requete.url.path)

    async def _http(requete: Request, erreur: Exception) -> JSONResponse:
        assert isinstance(erreur, StarletteHTTPException)
        return erreur_http(erreur.status_code).en_reponse(requete.url.path)

    async def _inattendue(requete: Request, erreur: Exception) -> JSONResponse:
        return erreur_inattendue(erreur).en_reponse(requete.url.path)

    application.add_exception_handler(DomaineException, _metier)
    application.add_exception_handler(ConflitDeDonnees, _contrainte)
    application.add_exception_handler(ModificationConcurrente, _concurrence)
    application.add_exception_handler(RequestValidationError, _validation)
    application.add_exception_handler(StarletteHTTPException, _http)
    application.add_exception_handler(Exception, _inattendue)
