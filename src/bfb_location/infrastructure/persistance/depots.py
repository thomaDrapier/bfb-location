"""Adaptateurs de sortie : réalisent les ports « référentiels » avec SQLAlchemy et une base SQL.

Leur rôle est celui de traducteurs : ils convertissent les objets du domaine en lignes de table
et inversement. Remplacer la base de données revient à écrire d'autres adaptateurs ;
ni le domaine ni les cas d'usage ne changent.

Les référentiels travaillent dans la transaction du cas d'usage en cours, fournie par le
``GestionnaireTransactions``.
"""

from __future__ import annotations

import uuid
from datetime import date
from typing import Any

from sqlalchemy import Select, exists, select
from sqlalchemy.orm import Session

from bfb_location.application.ports.sortie import ClientRepository, ContratRepository, VehiculeRepository
from bfb_location.domain.client import Adresse, Client, ClientId, NumeroPermis
from bfb_location.domain.contrat import Contrat, ContratId, EtatContrat, FiltreContrats, Periode
from bfb_location.domain.vehicule import EtatVehicule, Immatriculation, Motorisation, Vehicule, VehiculeId
from bfb_location.infrastructure.persistance.base import GestionnaireTransactions
from bfb_location.infrastructure.persistance.lignes import ClientLigne, ContratLigne, VehiculeLigne

ETATS_ACTIFS = [etat.value for etat in EtatContrat if etat.est_actif]
"""Les états « actifs » sont définis par le domaine ; on ne recopie pas la liste ici."""


class _DepotSql:
    def __init__(self, transactions: GestionnaireTransactions) -> None:
        self._transactions = transactions

    @property
    def _session(self) -> Session:
        return self._transactions.session()

    def _lister(self, requete: Select[Any]) -> list[Any]:
        return list(self._session.scalars(requete).all())


# ---------------------------------------------------------------------------------------- clients


class ClientRepositorySql(_DepotSql, ClientRepository):

    def enregistrer(self, client: Client) -> Client:
        # Si le client existe déjà, on reprend sa ligne (avec son numéro de version) et on la met
        # à jour ; sinon on en prépare une nouvelle.
        ligne = self._session.get(ClientLigne, str(client.id))
        if ligne is None:
            ligne = ClientLigne(id=str(client.id))
            self._session.add(ligne)
        ligne.nom = client.nom
        ligne.prenom = client.prenom
        ligne.nom_normalise = client.nom_normalise
        ligne.prenom_normalise = client.prenom_normalise
        ligne.date_naissance = client.date_naissance
        ligne.numero_permis = client.numero_permis.valeur
        ligne.adresse_rue = client.adresse.rue
        ligne.adresse_code_postal = client.adresse.code_postal
        ligne.adresse_ville = client.adresse.ville
        ligne.adresse_pays = client.adresse.pays or Adresse.PAYS_PAR_DEFAUT
        return client

    def trouver_par_id(self, id: ClientId) -> Client | None:
        ligne = self._session.get(ClientLigne, str(id))
        return _client(ligne) if ligne is not None else None

    def trouver_par_identite(self, nom_normalise: str, prenom_normalise: str, date_naissance: date) -> Client | None:
        lignes = self._lister(select(ClientLigne).where(
            ClientLigne.nom_normalise == nom_normalise,
            ClientLigne.prenom_normalise == prenom_normalise,
            ClientLigne.date_naissance == date_naissance))
        return _client(lignes[0]) if lignes else None

    def trouver_par_numero_permis(self, numero_permis: NumeroPermis) -> Client | None:
        lignes = self._lister(select(ClientLigne).where(ClientLigne.numero_permis == numero_permis.valeur))
        return _client(lignes[0]) if lignes else None

    def lister_tous(self) -> list[Client]:
        requete = select(ClientLigne).order_by(ClientLigne.nom_normalise, ClientLigne.prenom_normalise)
        return [_client(ligne) for ligne in self._lister(requete)]

    def supprimer(self, id: ClientId) -> None:
        ligne = self._session.get(ClientLigne, str(id))
        if ligne is not None:
            self._session.delete(ligne)


def _client(ligne: ClientLigne) -> Client:
    return Client.reconstituer(
        ClientId(uuid.UUID(ligne.id)),
        ligne.nom,
        ligne.prenom,
        ligne.date_naissance,
        NumeroPermis(ligne.numero_permis),
        Adresse(ligne.adresse_rue, ligne.adresse_code_postal, ligne.adresse_ville, ligne.adresse_pays))


# ---------------------------------------------------------------------------------------- véhicules


class VehiculeRepositorySql(_DepotSql, VehiculeRepository):

    def enregistrer(self, vehicule: Vehicule) -> Vehicule:
        ligne = self._session.get(VehiculeLigne, str(vehicule.id))
        if ligne is None:
            ligne = VehiculeLigne(id=str(vehicule.id))
            self._session.add(ligne)
        ligne.marque = vehicule.marque
        ligne.modele = vehicule.modele
        ligne.motorisation = vehicule.motorisation.value
        ligne.couleur = vehicule.couleur
        ligne.immatriculation = vehicule.immatriculation.valeur
        ligne.date_acquisition = vehicule.date_acquisition
        ligne.etat = vehicule.etat.value
        return vehicule

    def trouver_par_id(self, id: VehiculeId) -> Vehicule | None:
        ligne = self._session.get(VehiculeLigne, str(id))
        return _vehicule(ligne) if ligne is not None else None

    def trouver_par_id_avec_verrou(self, id: VehiculeId) -> Vehicule | None:
        """Lit le véhicule en posant un verrou d'écriture sur sa ligne (``SELECT … FOR UPDATE``).
        Une autre transaction qui demande le même verrou attend que la première soit terminée.

        SQLite ignore ``FOR UPDATE`` : la base entière y est verrouillée dès le début de la
        transaction (voir ``base.creer_moteur``), ce qui donne la même garantie."""
        requete = (select(VehiculeLigne).where(VehiculeLigne.id == str(id))
                   .with_for_update()
                   .execution_options(populate_existing=True))
        lignes = self._lister(requete)
        return _vehicule(lignes[0]) if lignes else None

    def trouver_par_immatriculation(self, immatriculation: Immatriculation) -> Vehicule | None:
        lignes = self._lister(select(VehiculeLigne).where(VehiculeLigne.immatriculation == immatriculation.valeur))
        return _vehicule(lignes[0]) if lignes else None

    def lister_tous(self) -> list[Vehicule]:
        return [_vehicule(ligne) for ligne in self._lister(select(VehiculeLigne).order_by(VehiculeLigne.immatriculation))]

    def lister_par_etat(self, etat: EtatVehicule) -> list[Vehicule]:
        requete = select(VehiculeLigne).where(VehiculeLigne.etat == etat.value).order_by(VehiculeLigne.immatriculation)
        return [_vehicule(ligne) for ligne in self._lister(requete)]

    def supprimer(self, id: VehiculeId) -> None:
        ligne = self._session.get(VehiculeLigne, str(id))
        if ligne is not None:
            self._session.delete(ligne)


def _vehicule(ligne: VehiculeLigne) -> Vehicule:
    return Vehicule.reconstituer(
        VehiculeId(uuid.UUID(ligne.id)),
        ligne.marque,
        ligne.modele,
        Motorisation(ligne.motorisation),
        ligne.couleur,
        Immatriculation(ligne.immatriculation),
        ligne.date_acquisition,
        EtatVehicule(ligne.etat))


# ---------------------------------------------------------------------------------------- contrats


class ContratRepositorySql(_DepotSql, ContratRepository):

    def enregistrer(self, contrat: Contrat) -> Contrat:
        ligne = self._session.get(ContratLigne, str(contrat.id))
        if ligne is None:
            ligne = ContratLigne(id=str(contrat.id))
            self._session.add(ligne)
        ligne.client_id = str(contrat.client_id)
        ligne.vehicule_id = str(contrat.vehicule_id)
        ligne.date_debut = contrat.periode.debut
        ligne.date_fin = contrat.periode.fin
        ligne.etat = contrat.etat.value
        ligne.date_retour_effective = contrat.date_retour_effective
        ligne.motif_cloture = contrat.motif_cloture
        return contrat

    def trouver_par_id(self, id: ContratId) -> Contrat | None:
        ligne = self._session.get(ContratLigne, str(id))
        return _contrat(ligne) if ligne is not None else None

    def rechercher(self, filtre: FiltreContrats) -> list[Contrat]:
        """Construit la requête à la volée : seuls les critères renseignés donnent lieu à une condition SQL."""
        requete = select(ContratLigne)
        if filtre.etat is not None:
            requete = requete.where(ContratLigne.etat == filtre.etat.value)
        if filtre.client_id is not None:
            requete = requete.where(ContratLigne.client_id == str(filtre.client_id))
        if filtre.vehicule_id is not None:
            requete = requete.where(ContratLigne.vehicule_id == str(filtre.vehicule_id))
        return self._contrats(requete)

    def lister_par_etat(self, etat: EtatContrat) -> list[Contrat]:
        return self._contrats(select(ContratLigne).where(ContratLigne.etat == etat.value))

    def lister_actifs_du_vehicule(self, vehicule_id: VehiculeId) -> list[Contrat]:
        return self._contrats(select(ContratLigne).where(ContratLigne.vehicule_id == str(vehicule_id),
                                                         ContratLigne.etat.in_(ETATS_ACTIFS)))

    def lister_actifs(self) -> list[Contrat]:
        return self._contrats(select(ContratLigne).where(ContratLigne.etat.in_(ETATS_ACTIFS)))

    def existe_pour_client(self, client_id: ClientId) -> bool:
        return bool(self._session.scalar(select(exists().where(ContratLigne.client_id == str(client_id)))))

    def existe_pour_vehicule(self, vehicule_id: VehiculeId) -> bool:
        return bool(self._session.scalar(select(exists().where(ContratLigne.vehicule_id == str(vehicule_id)))))

    def _contrats(self, requete: Select[Any]) -> list[Contrat]:
        """Exécute la requête et renvoie les contrats, du plus ancien au plus récent (par date de début)."""
        return [_contrat(ligne) for ligne in self._lister(requete.order_by(ContratLigne.date_debut))]


def _contrat(ligne: ContratLigne) -> Contrat:
    return Contrat.reconstituer(
        ContratId(uuid.UUID(ligne.id)),
        ClientId(uuid.UUID(ligne.client_id)),
        VehiculeId(uuid.UUID(ligne.vehicule_id)),
        Periode(ligne.date_debut, ligne.date_fin),
        EtatContrat(ligne.etat),
        ligne.date_retour_effective,
        ligne.motif_cloture)
