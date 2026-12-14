"""Création de l'application web : assemblage, routes, gestion des erreurs, documentation, cycle de vie."""

from __future__ import annotations

import logging
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager
from zoneinfo import ZoneInfo

from fastapi import FastAPI
from sqlalchemy import text

from bfb_location import __version__
from bfb_location.infrastructure.config.assemblage import Contexte, assembler
from bfb_location.infrastructure.config.parametres import Parametres
from bfb_location.infrastructure.demo.horloge import routeur_horloge_demo
from bfb_location.infrastructure.demo.jeu_de_donnees import charger_jeu_de_donnees
from bfb_location.infrastructure.horloge import HorlogeReglable
from bfb_location.infrastructure.planification import PlanificateurActualisation
from bfb_location.infrastructure.web import erreurs
from bfb_location.infrastructure.web.clients import routeur_clients
from bfb_location.infrastructure.web.contrats import routeur_contrats
from bfb_location.infrastructure.web.vehicules import routeur_vehicules

journal = logging.getLogger(__name__)

DESCRIPTION = """\
API de gestion des clients, des véhicules et des contrats de location.

**Principales règles métier**
- un client est unique par son nom, son prénom et sa date de naissance ;
- deux clients ne peuvent pas avoir le même numéro de permis ;
- un véhicule est unique par son immatriculation ;
- un véhicule ne peut être loué que par un seul client sur une période donnée ;
- un véhicule en panne ne peut pas être loué, et ses contrats en attente sont annulés ;
- un contrat dont la date de fin est dépassée passe « en retard » ; si ce retard empêche \
le contrat suivant de démarrer, ce dernier est annulé.

Les erreurs sont renvoyées au format *Problem Details* (RFC 9457), avec un champ `code` stable.
"""

ETIQUETTES = [
    {"name": "Clients", "description": "Gestion des clients (personnes physiques)"},
    {"name": "Contrats", "description": "Contrats de location : réservation, annulation, restitution, suivi dans le temps"},
    {"name": "Démonstration", "description": "Voyage dans le temps (disponible uniquement avec le profil « demo »)"},
    {"name": "Supervision", "description": "État de santé de l'application"},
    {"name": "Véhicules", "description": "Gestion du parc, des pannes et des disponibilités"},
]


def creer_application(parametres: Parametres | None = None) -> FastAPI:
    """Assemble l'application et renvoie l'application web prête à être servie (par uvicorn, ou par les tests)."""
    contexte = assembler(parametres if parametres is not None else Parametres.pour_profil())

    application = FastAPI(
        title="BFB – Gestion des locations automobiles",
        version=f"v1 ({__version__})",
        description=DESCRIPTION,
        openapi_tags=ETIQUETTES,
        lifespan=_cycle_de_vie(contexte),
        swagger_ui_parameters={"operationsSorter": "alpha", "tagsSorter": "alpha"},
    )
    application.state.contexte = contexte
    erreurs.installer(application)

    application.include_router(routeur_clients(contexte.clients))
    application.include_router(routeur_vehicules(contexte.vehicules))
    application.include_router(routeur_contrats(contexte.contrats, contexte.actualisation))
    if isinstance(contexte.horloge, HorlogeReglable):
        application.include_router(routeur_horloge_demo(contexte.horloge, contexte.actualisation))

    @application.get("/health", tags=["Supervision"], summary="État de santé de l'application")
    def sante() -> dict[str, str]:
        with contexte.moteur.connect() as connexion:
            connexion.execute(text("SELECT 1"))
        return {"status": "UP"}

    return application


def _cycle_de_vie(contexte: Contexte):  # type: ignore[no-untyped-def]
    """Ce qui se passe au démarrage du serveur, et à son arrêt."""
    parametres = contexte.parametres

    @asynccontextmanager
    async def cycle_de_vie(_: FastAPI) -> AsyncIterator[None]:
        if parametres.demo_jeu_de_donnees:
            charger_jeu_de_donnees(contexte.clients, contexte.vehicules, contexte.contrats, contexte.horloge)
        planificateur = None
        if parametres.actualisation_planifiee:
            planificateur = PlanificateurActualisation(contexte.actualisation, parametres.actualisation_heure,
                                                       ZoneInfo(parametres.fuseau_horaire))
            planificateur.demarrer()
        try:
            yield
        finally:
            if planificateur is not None:
                planificateur.arreter()
            contexte.fermer()

    return cycle_de_vie
