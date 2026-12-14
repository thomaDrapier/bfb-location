"""Adaptateur d'entrée REST pour les contrats de location.

Les changements d'état ne passent pas par un « PUT etat=… » mais par des actions nommées
(``/annulation``, ``/restitution``) : l'API parle le langage du métier et il est impossible de
demander une transition qui n'existe pas.
"""

from __future__ import annotations

from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Body, Query, Response

from bfb_location.application.ports.entree import ActualisationContratsUseCase, ContratUseCases
from bfb_location.domain.client import ClientId
from bfb_location.domain.contrat import ContratId, EtatContrat, FiltreContrats
from bfb_location.domain.vehicule import VehiculeId
from bfb_location.infrastructure.web.dto import (
    AnnulationRequest,
    ContratRequest,
    ContratResponse,
    RapportActualisationResponse,
)

PREFIXE = "/api/v1/contrats"


def routeur_contrats(contrats: ContratUseCases, actualisation: ActualisationContratsUseCase) -> APIRouter:
    routeur = APIRouter(prefix=PREFIXE, tags=["Contrats"])

    @routeur.post("", status_code=201, summary="Créer un contrat de location", response_model_exclude_none=True,
                  description="Refusé si le véhicule est en panne (422) ou déjà réservé sur la période (409). "
                              "Le contrat est créé EN_ATTENTE, ou directement EN_COURS s'il commence aujourd'hui.")
    def creer(requete: ContratRequest, reponse: Response) -> ContratResponse:
        contrat = contrats.creer(requete.vers_demande())
        reponse.headers["Location"] = f"{PREFIXE}/{contrat.id}"
        return ContratResponse.depuis(contrat)

    @routeur.get("", summary="Rechercher des contrats", response_model_exclude_none=True,
                 description="Tous les filtres sont facultatifs et se cumulent : état, client, véhicule.")
    def rechercher(etat: EtatContrat | None = None,
                   client_id: Annotated[UUID | None, Query(alias="clientId")] = None,
                   vehicule_id: Annotated[UUID | None, Query(alias="vehiculeId")] = None) -> list[ContratResponse]:
        filtre = FiltreContrats(etat,
                                ClientId(client_id) if client_id else None,
                                VehiculeId(vehicule_id) if vehicule_id else None)
        return ContratResponse.depuis_liste(contrats.rechercher(filtre))

    # Déclarée avant « /{id} » pour ne pas être confondue avec un identifiant.
    @routeur.post("/actualisation", summary="Appliquer les effets du temps qui passe",
                  response_model_exclude_none=True,
                  description="Démarre les contrats dont la date de début est arrivée, passe EN_RETARD ceux dont la "
                              "date de fin est dépassée, et annule ceux qui ne peuvent pas démarrer parce que le "
                              "véhicule n'a pas été rendu. Ce traitement tourne tout seul chaque nuit ; ce point "
                              "d'entrée permet de le déclencher à la demande. Le relancer ne change rien de plus "
                              "(idempotent).")
    def actualiser() -> RapportActualisationResponse:
        return RapportActualisationResponse.depuis(actualisation.actualiser())

    @routeur.get("/{id}", summary="Consulter un contrat", response_model_exclude_none=True)
    def trouver(id: UUID) -> ContratResponse:
        return ContratResponse.depuis(contrats.trouver(ContratId(id)))

    @routeur.post("/{id}/annulation", summary="Annuler un contrat", response_model_exclude_none=True,
                  description="Possible uniquement tant que le contrat est EN_ATTENTE. Le corps est facultatif.")
    def annuler(id: UUID, requete: Annotated[AnnulationRequest | None, Body()] = None) -> ContratResponse:
        motif = requete.motif if requete is not None else None
        return ContratResponse.depuis(contrats.annuler(ContratId(id), motif))

    @routeur.post("/{id}/restitution", summary="Enregistrer la restitution du véhicule",
                  response_model_exclude_none=True,
                  description="Le contrat (EN_COURS ou EN_RETARD) passe TERMINE et le véhicule redevient DISPONIBLE.")
    def restituer(id: UUID) -> ContratResponse:
        return ContratResponse.depuis(contrats.restituer(ContratId(id)))

    return routeur
