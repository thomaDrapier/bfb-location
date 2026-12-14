"""Le contrat de location : il lie un client et un véhicule sur une période."""

from __future__ import annotations

import uuid
from dataclasses import dataclass
from datetime import date
from enum import StrEnum

from bfb_location.domain.client import ClientId
from bfb_location.domain.commun import DonneeInvalideException, RegleMetierException, requis
from bfb_location.domain.vehicule import VehiculeId


@dataclass(frozen=True)
class ContratId:
    """Identifiant d'un contrat de location (c'est « l'identifiant » demandé par le sujet)."""

    valeur: uuid.UUID

    def __post_init__(self) -> None:
        requis(self.valeur, "L'identifiant du contrat")

    @classmethod
    def generer(cls) -> ContratId:
        return cls(uuid.uuid4())

    def __str__(self) -> str:
        return str(self.valeur)


@dataclass(frozen=True)
class Periode:
    """Période de location, du jour de début au jour de fin **inclus** (objet-valeur).

    Le sujet parle de « date » de début et de fin : on raisonne donc à la journée. Les deux
    bornes sont incluses, ce qui signifie qu'un véhicule rendu le 10 ne peut repartir que le 11
    (la journée du retour sert de marge pour le contrôle et le nettoyage).
    """

    debut: date
    fin: date

    def __post_init__(self) -> None:
        requis(self.debut, "La date de début")
        requis(self.fin, "La date de fin")
        if self.fin < self.debut:
            raise DonneeInvalideException(
                f"La date de fin ({self.fin}) ne peut pas précéder la date de début ({self.debut}).",
                code="PERIODE_INVALIDE")

    def chevauche(self, autre: Periode) -> bool:
        """Deux périodes se chevauchent si elles ont au moins un jour en commun.
        C'est le cœur de la règle « un véhicule ne peut être loué que par un seul client sur une période donnée »."""
        return self.debut <= autre.fin and autre.debut <= self.fin

    def contient(self, jour: date) -> bool:
        return self.debut <= jour <= self.fin

    def nombre_de_jours(self) -> int:
        """Durée en jours, bornes incluses : du 1er au 3 = 3 jours."""
        return (self.fin - self.debut).days + 1

    def __str__(self) -> str:
        return f"du {self.debut} au {self.fin}"


class EtatContrat(StrEnum):
    """États d'un contrat de location et transitions autorisées (machine à états).

    ::

                       ┌──────────▶ ANNULE
                       │
        EN_ATTENTE ────┴──▶ EN_COURS ──────────────▶ TERMINE
                                │                       ▲
                                └──▶ EN_RETARD ─────────┘

    ``TERMINE`` et ``ANNULE`` sont des états finaux : on n'en sort plus.
    Tout le reste du code s'appuie sur ``peut_passer_a`` : il n'existe qu'un seul endroit
    où les transitions sont décrites.
    """

    EN_ATTENTE = "EN_ATTENTE"
    """Réservé : la date de début n'est pas encore arrivée."""
    EN_COURS = "EN_COURS"
    """Le client a le véhicule et la date de fin n'est pas dépassée."""
    TERMINE = "TERMINE"
    """Le véhicule a été rendu."""
    EN_RETARD = "EN_RETARD"
    """La date de fin est dépassée et le véhicule n'a pas été rendu."""
    ANNULE = "ANNULE"
    """La location n'aura pas lieu (demande du client, panne, véhicule non rendu à temps…)."""

    def peut_passer_a(self, cible: EtatContrat) -> bool:
        """Indique si l'on a le droit de passer de cet état à l'état ``cible``."""
        return cible in _TRANSITIONS[self]

    @property
    def est_actif(self) -> bool:
        """Un contrat actif mobilise (ou va mobiliser) le véhicule : il compte dans le calcul des disponibilités."""
        return self in (EtatContrat.EN_ATTENTE, EtatContrat.EN_COURS, EtatContrat.EN_RETARD)

    @property
    def vehicule_chez_le_client(self) -> bool:
        """Le véhicule est physiquement chez le client."""
        return self in (EtatContrat.EN_COURS, EtatContrat.EN_RETARD)


_TRANSITIONS: dict[EtatContrat, frozenset[EtatContrat]] = {
    EtatContrat.EN_ATTENTE: frozenset({EtatContrat.EN_COURS, EtatContrat.ANNULE}),
    EtatContrat.EN_COURS: frozenset({EtatContrat.EN_RETARD, EtatContrat.TERMINE}),
    EtatContrat.EN_RETARD: frozenset({EtatContrat.TERMINE}),
    EtatContrat.TERMINE: frozenset(),
    EtatContrat.ANNULE: frozenset(),
}


class Contrat:
    """Un contrat de location (agrégat du domaine).

    Le contrat ne contient pas les objets Client et Vehicule mais seulement leurs
    **identifiants**. Chaque agrégat reste ainsi indépendant : on peut charger, modifier et
    enregistrer un contrat sans toucher à la fiche du client.

    Comme pour le véhicule, l'état ne change que par des actions métier nommées, qui
    s'appuient toutes sur la machine à états décrite dans ``EtatContrat``.

    On ne construit pas un contrat directement : on utilise ``Contrat.creer`` ou ``Contrat.reconstituer``.
    """

    LONGUEUR_MAX_MOTIF = 255

    def __init__(self, id: ContratId, client_id: ClientId, vehicule_id: VehiculeId, periode: Periode,
                 etat: EtatContrat, date_retour_effective: date | None, motif_cloture: str | None) -> None:
        self._id = requis(id, "L'identifiant du contrat")
        self._client_id = requis(client_id, "Le client du contrat")
        self._vehicule_id = requis(vehicule_id, "Le véhicule du contrat")
        self._periode = requis(periode, "La période du contrat")
        self._etat = requis(etat, "L'état du contrat")
        self._date_retour_effective = date_retour_effective
        """Jour où le véhicule a réellement été rendu (vide tant que le contrat n'est pas terminé)."""
        self._motif_cloture = motif_cloture
        """Raison d'une annulation ou d'une fin anticipée (vide pour un contrat qui se déroule normalement)."""

    @classmethod
    def creer(cls, client_id: ClientId, vehicule_id: VehiculeId, periode: Periode, aujourdhui: date) -> Contrat:
        """Crée un nouveau contrat, toujours « en attente ».

        Règle proposée : on ne crée pas de contrat dans le passé. Un contrat qui commence
        aujourd'hui est accepté ; c'est le cas d'usage qui le démarrera aussitôt.
        """
        requis(periode, "La période du contrat")
        if periode.debut < aujourdhui:
            raise DonneeInvalideException(
                f"La date de début ({periode.debut}) ne peut pas être antérieure à aujourd'hui ({aujourdhui}).",
                code="CONTRAT_DANS_LE_PASSE")
        return cls(ContratId.generer(), client_id, vehicule_id, periode, EtatContrat.EN_ATTENTE, None, None)

    @classmethod
    def reconstituer(cls, id: ContratId, client_id: ClientId, vehicule_id: VehiculeId, periode: Periode,
                     etat: EtatContrat, date_retour_effective: date | None, motif_cloture: str | None) -> Contrat:
        """Reconstruit un contrat déjà enregistré (appelé par l'adaptateur de persistance)."""
        return cls(id, client_id, vehicule_id, periode, etat, date_retour_effective, motif_cloture)

    # ------------------------------------------------------------------ actions métier

    def demarrer(self) -> None:
        """La date de début est arrivée et le véhicule est remis au client."""
        self._passer_a(EtatContrat.EN_COURS)

    def marquer_en_retard(self) -> None:
        """La date de fin est dépassée et le véhicule n'a pas été rendu."""
        self._passer_a(EtatContrat.EN_RETARD)

    def terminer(self, date_retour: date, motif: str | None = None) -> None:
        """La location prend fin (véhicule rendu, ou immobilisé par une panne).

        :param date_retour: jour où le véhicule a réellement été récupéré
        :param motif: explication en cas de fin inhabituelle, ``None`` pour un retour normal
        """
        requis(date_retour, "La date de retour")
        self._passer_a(EtatContrat.TERMINE)
        self._date_retour_effective = date_retour
        self._motif_cloture = self._nettoyer_motif(motif)

    def annuler(self, motif: str | None) -> None:
        """La location n'aura pas lieu. Seul un contrat encore « en attente » peut être annulé."""
        self._passer_a(EtatContrat.ANNULE)
        self._motif_cloture = self._nettoyer_motif(motif)

    def _passer_a(self, cible: EtatContrat) -> None:
        if not self._etat.peut_passer_a(cible):
            raise RegleMetierException(
                "TRANSITION_CONTRAT_INTERDITE",
                f"Un contrat à l'état {self._etat} ne peut pas passer à l'état {cible}.")
        self._etat = cible

    @classmethod
    def _nettoyer_motif(cls, motif: str | None) -> str | None:
        if motif is None or not motif.strip():
            return None
        return motif.strip()[: cls.LONGUEUR_MAX_MOTIF]

    # ------------------------------------------------------------------ questions posées au contrat

    def doit_demarrer_au(self, jour: date) -> bool:
        """Le contrat est en attente et sa date de début est arrivée (ou dépassée)."""
        return self._etat is EtatContrat.EN_ATTENTE and jour >= self._periode.debut

    def est_en_retard_au(self, jour: date) -> bool:
        """Le contrat est en cours alors que sa date de fin est dépassée : le client est en retard."""
        return self._etat is EtatContrat.EN_COURS and jour > self._periode.fin

    def occupe_le_vehicule_sur(self, demandee: Periode, aujourdhui: date) -> bool:
        """Ce contrat empêche-t-il de louer le même véhicule sur la période demandée ?

        - Un contrat terminé ou annulé ne bloque plus rien.
        - Un contrat en attente ou en cours bloque sa propre période.
        - Un contrat en retard bloque aussi jusqu'à aujourd'hui inclus : sa date de fin est
          dépassée mais le véhicule n'est toujours pas revenu.
        """
        if not self._etat.est_actif:
            return False
        occupee = self._periode
        if self._etat is EtatContrat.EN_RETARD and aujourdhui > self._periode.fin:
            occupee = Periode(self._periode.debut, aujourdhui)
        return occupee.chevauche(demandee)

    # ------------------------------------------------------------------ lecture

    @property
    def id(self) -> ContratId:
        return self._id

    @property
    def client_id(self) -> ClientId:
        return self._client_id

    @property
    def vehicule_id(self) -> VehiculeId:
        return self._vehicule_id

    @property
    def periode(self) -> Periode:
        return self._periode

    @property
    def etat(self) -> EtatContrat:
        return self._etat

    @property
    def date_retour_effective(self) -> date | None:
        return self._date_retour_effective

    @property
    def motif_cloture(self) -> str | None:
        return self._motif_cloture

    def __eq__(self, autre: object) -> bool:
        """Deux objets Contrat représentent le même contrat s'ils ont le même identifiant."""
        return isinstance(autre, Contrat) and self._id == autre._id

    def __hash__(self) -> int:
        return hash(self._id)

    def __repr__(self) -> str:
        return f"Contrat[{self._id}, {self._periode}, {self._etat}]"


@dataclass(frozen=True)
class FiltreContrats:
    """Critères de recherche de contrats. Chaque critère est facultatif : ``None`` signifie
    « peu importe ». Les critères renseignés se cumulent (ET logique)."""

    etat: EtatContrat | None = None
    client_id: ClientId | None = None
    vehicule_id: VehiculeId | None = None

    @classmethod
    def aucun(cls) -> FiltreContrats:
        """Aucun critère : tous les contrats."""
        return cls()

    def accepte(self, contrat: Contrat) -> bool:
        """Indique si un contrat correspond à tous les critères renseignés."""
        return ((self.etat is None or self.etat is contrat.etat)
                and (self.client_id is None or self.client_id == contrat.client_id)
                and (self.vehicule_id is None or self.vehicule_id == contrat.vehicule_id))
