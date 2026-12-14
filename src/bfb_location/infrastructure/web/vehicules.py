"""Adaptateur d'entrée REST pour les véhicules du parc."""

from __future__ import annotations

from datetime import date
from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Query, Response

from bfb_location.application.ports.entree import VehiculeUseCases
from bfb_location.domain.contrat import Periode
from bfb_location.domain.vehicule import EtatVehicule, VehiculeId
from bfb_location.infrastructure.web.dto import DeclarationPanneResponse, VehiculeRequest, VehiculeResponse

PREFIXE = "/api/v1/vehicules"


def routeur_vehicules(vehicules: VehiculeUseCases) -> APIRouter:
    routeur = APIRouter(prefix=PREFIXE, tags=["Véhicules"])

    @routeur.post("", status_code=201, summary="Ajouter un véhicule au parc",
                  description="Le véhicule est créé à l'état DISPONIBLE. Refusé (409) si l'immatriculation existe déjà.")
    def creer(requete: VehiculeRequest, reponse: Response) -> VehiculeResponse:
        vehicule = vehicules.creer(requete.vers_donnees())
        reponse.headers["Location"] = f"{PREFIXE}/{vehicule.id}"
        return VehiculeResponse.depuis(vehicule)

    @routeur.get("", summary="Lister les véhicules", description="Filtre facultatif sur l'état.")
    def lister(etat: EtatVehicule | None = None) -> list[VehiculeResponse]:
        return [VehiculeResponse.depuis(vehicule) for vehicule in vehicules.lister(etat)]

    # Déclarée avant « /{id} » : sinon « disponibles » serait pris pour un identifiant.
    @routeur.get("/disponibles", summary="Lister les véhicules louables sur une période",
                 description="Renvoie les véhicules qui ne sont pas en panne et n'ont aucun contrat actif "
                             "sur la période demandée (bornes incluses).")
    def lister_louables(date_debut: Annotated[date, Query(alias="dateDebut")],
                        date_fin: Annotated[date, Query(alias="dateFin")]) -> list[VehiculeResponse]:
        return [VehiculeResponse.depuis(vehicule)
                for vehicule in vehicules.lister_louables(Periode(date_debut, date_fin))]

    @routeur.get("/{id}", summary="Consulter un véhicule")
    def trouver(id: UUID) -> VehiculeResponse:
        return VehiculeResponse.depuis(vehicules.trouver(VehiculeId(id)))

    @routeur.put("/{id}", summary="Modifier la fiche d'un véhicule",
                 description="L'état ne se modifie pas ici : utiliser les actions « panne » et « remise en service ».")
    def modifier(id: UUID, requete: VehiculeRequest) -> VehiculeResponse:
        return VehiculeResponse.depuis(vehicules.modifier(VehiculeId(id), requete.vers_donnees()))

    @routeur.post("/{id}/panne", summary="Déclarer un véhicule en panne", response_model_exclude_none=True,
                  description="Le véhicule passe EN_PANNE. Ses contrats en attente sont annulés automatiquement ; "
                              "s'il était en location, le contrat en cours est clôturé à la date du jour.")
    def declarer_en_panne(id: UUID) -> DeclarationPanneResponse:
        return DeclarationPanneResponse.depuis(vehicules.declarer_en_panne(VehiculeId(id)))

    @routeur.post("/{id}/remise-en-service", summary="Remettre en service un véhicule réparé",
                  description="Le véhicule redevient DISPONIBLE.")
    def remettre_en_service(id: UUID) -> VehiculeResponse:
        return VehiculeResponse.depuis(vehicules.remettre_en_service(VehiculeId(id)))

    @routeur.delete("/{id}", status_code=204, summary="Retirer un véhicule du parc",
                    description="Refusé (422) si le véhicule possède des contrats.")
    def supprimer(id: UUID) -> None:
        vehicules.supprimer(VehiculeId(id))

    return routeur
