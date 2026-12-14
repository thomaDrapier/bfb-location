"""Cas d'usage des clients."""

from __future__ import annotations

from bfb_location.application.ports.entree import ClientUseCases, DonneesClient
from bfb_location.application.ports.sortie import ClientRepository, ContratRepository, Horloge
from bfb_location.domain.client import Adresse, Client, ClientId, NumeroPermis
from bfb_location.domain.commun import ConflitException, IntrouvableException, RegleMetierException


class ClientService(ClientUseCases):
    """Un service applicatif ne contient pas de règle métier « de fond » : il *orchestre*.
    Il charge les objets du domaine, leur demande de faire le travail, puis les enregistre.
    Remarquez qu'il n'y a ici aucun import de framework : cette classe est du Python pur,
    assemblée par la couche infrastructure."""

    def __init__(self, clients: ClientRepository, contrats: ContratRepository, horloge: Horloge) -> None:
        self._clients = clients
        self._contrats = contrats
        self._horloge = horloge

    def creer(self, donnees: DonneesClient) -> Client:
        client = Client.creer(donnees.nom, donnees.prenom, donnees.date_naissance,
                              NumeroPermis(donnees.numero_permis), _adresse(donnees), self._horloge.aujourdhui())
        self._verifier_unicite(client)
        return self._clients.enregistrer(client)

    def modifier(self, id: ClientId, donnees: DonneesClient) -> Client:
        client = self.trouver(id)
        client.modifier(donnees.nom, donnees.prenom, donnees.date_naissance,
                        NumeroPermis(donnees.numero_permis), _adresse(donnees), self._horloge.aujourdhui())
        self._verifier_unicite(client)
        return self._clients.enregistrer(client)

    def trouver(self, id: ClientId) -> Client:
        client = self._clients.trouver_par_id(id)
        if client is None:
            raise IntrouvableException("CLIENT_INTROUVABLE", f"Aucun client ne porte l'identifiant {id}.")
        return client

    def lister(self) -> list[Client]:
        return self._clients.lister_tous()

    def supprimer(self, id: ClientId) -> None:
        client = self.trouver(id)
        if self._contrats.existe_pour_client(id):
            raise RegleMetierException(
                "CLIENT_AVEC_CONTRATS",
                f"Le client {client.prenom} {client.nom} possède des contrats : il ne peut pas être supprimé.")
        self._clients.supprimer(id)

    def _verifier_unicite(self, client: Client) -> None:
        """Règles du sujet :
        « un client doit être unique (nom, prénom, date de naissance) » et
        « deux clients distincts ne peuvent pas avoir le même numéro de permis ».

        La comparaison des identifiants évite qu'un client entre en conflit avec lui-même lors d'une modification.
        """
        homonyme = self._clients.trouver_par_identite(client.nom_normalise, client.prenom_normalise,
                                                      client.date_naissance)
        if homonyme is not None and homonyme.id != client.id:
            raise ConflitException(
                "CLIENT_DEJA_EXISTANT",
                f"Un client nommé {homonyme.prenom} {homonyme.nom} et né le {homonyme.date_naissance} existe déjà.")
        titulaire = self._clients.trouver_par_numero_permis(client.numero_permis)
        if titulaire is not None and titulaire.id != client.id:
            raise ConflitException(
                "PERMIS_DEJA_ATTRIBUE",
                f"Le numéro de permis {client.numero_permis} appartient déjà à un autre client.")


def _adresse(donnees: DonneesClient) -> Adresse:
    return Adresse(donnees.rue, donnees.code_postal, donnees.ville, donnees.pays)  # type: ignore[arg-type]
