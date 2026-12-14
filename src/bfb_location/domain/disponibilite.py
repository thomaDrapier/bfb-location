"""Service du domaine : décide si un véhicule peut être loué sur une période.

Cette règle concerne à la fois un véhicule et *plusieurs* contrats : elle n'appartient donc à
aucun agrégat en particulier, d'où ce module dédié. Il ne fait que du calcul (aucun accès à la
base) : on lui fournit les contrats, il répond. Il est ainsi testable en quelques
millisecondes, sans base de données ni framework.
"""

from __future__ import annotations

from collections.abc import Iterable
from datetime import date

from bfb_location.domain.commun import ConflitException, RegleMetierException
from bfb_location.domain.contrat import Contrat, Periode
from bfb_location.domain.vehicule import Vehicule


def verifier(vehicule: Vehicule, demandee: Periode, contrats_du_vehicule: Iterable[Contrat],
             aujourdhui: date) -> None:
    """Vérifie les deux règles du sujet et lève une exception explicite si l'une est violée :

    1. un véhicule en panne ne peut pas être loué ;
    2. un véhicule ne peut être loué que par un seul client sur une période donnée.

    :param contrats_du_vehicule: les contrats existants de ce véhicule
    """
    if vehicule.est_en_panne:
        raise RegleMetierException(
            "VEHICULE_EN_PANNE",
            f"Le véhicule {vehicule.immatriculation} est en panne : il ne peut pas être loué.")
    for contrat in contrats_du_vehicule:
        if contrat.occupe_le_vehicule_sur(demandee, aujourdhui):
            raise ConflitException(
                "VEHICULE_DEJA_LOUE",
                f"Le véhicule {vehicule.immatriculation} est déjà réservé {contrat.periode} "
                f"(contrat {contrat.id}, état {contrat.etat}).")


def est_louable(vehicule: Vehicule, demandee: Periode, contrats_du_vehicule: Iterable[Contrat],
                aujourdhui: date) -> bool:
    """Même question que ``verifier``, mais avec une réponse oui/non (utile pour lister les véhicules libres)."""
    return not vehicule.est_en_panne and not any(
        contrat.occupe_le_vehicule_sur(demandee, aujourdhui) for contrat in contrats_du_vehicule)
