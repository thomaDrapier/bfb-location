"""Adaptateur d'entrée REST pour les clients."""

from __future__ import annotations

from uuid import UUID

from fastapi import APIRouter, Response

from bfb_location.application.ports.entree import ClientUseCases
from bfb_location.domain.client import ClientId
from bfb_location.infrastructure.web.dto import ClientRequest, ClientResponse

PREFIXE = "/api/v1/clients"


def routeur_clients(clients: ClientUseCases) -> APIRouter:
    routeur = APIRouter(prefix=PREFIXE, tags=["Clients"])

    @routeur.post("", status_code=201, summary="Créer un client",
                  description="Refusé (409) si un client de mêmes nom, prénom et date de naissance existe déjà, "
                              "ou si le numéro de permis appartient à un autre client.")
    def creer(requete: ClientRequest, reponse: Response) -> ClientResponse:
        client = clients.creer(requete.vers_donnees())
        # 201 Created + en-tête Location : l'adresse de la ressource qui vient d'être créée.
        reponse.headers["Location"] = f"{PREFIXE}/{client.id}"
        return ClientResponse.depuis(client)

    @routeur.get("", summary="Lister les clients")
    def lister() -> list[ClientResponse]:
        return [ClientResponse.depuis(client) for client in clients.lister()]

    @routeur.get("/{id}", summary="Consulter un client")
    def trouver(id: UUID) -> ClientResponse:
        return ClientResponse.depuis(clients.trouver(ClientId(id)))

    @routeur.put("/{id}", summary="Modifier un client", description="Les règles d'unicité sont revérifiées.")
    def modifier(id: UUID, requete: ClientRequest) -> ClientResponse:
        return ClientResponse.depuis(clients.modifier(ClientId(id), requete.vers_donnees()))

    @routeur.delete("/{id}", status_code=204, summary="Supprimer un client",
                    description="Refusé (422) si le client possède des contrats.")
    def supprimer(id: UUID) -> None:
        clients.supprimer(ClientId(id))

    return routeur
