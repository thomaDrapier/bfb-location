"""Outil de démonstration : régler la date du jour pour simuler « le temps qui passe ».

Ces adresses n'existent que si l'horloge réglable est activée (profil ``demo``). En
configuration normale, elles n'existent pas : personne ne peut changer la date d'une
application en production.
"""

from __future__ import annotations

import datetime as dt
from typing import Annotated

from fastapi import APIRouter
from pydantic import BaseModel

from bfb_location.application.ports.entree import ActualisationContratsUseCase
from bfb_location.infrastructure.horloge import HorlogeReglable
from bfb_location.infrastructure.web.dto import ModeleRequete, RapportActualisationResponse, facultatif, obligatoire


class ReglageHorloge(ModeleRequete):
    """Corps JSON attendu pour régler l'horloge."""

    date: Annotated[dt.date | None, obligatoire("La date est obligatoire.")] = facultatif("2026-12-20")


class EtatHorloge(BaseModel):
    """La date vue par l'application, et si elle a été imposée ou non."""

    date: dt.date
    imposee: bool


def routeur_horloge_demo(horloge: HorlogeReglable, actualisation: ActualisationContratsUseCase) -> APIRouter:
    routeur = APIRouter(prefix="/api/v1/demo/horloge", tags=["Démonstration"])

    def etat() -> EtatHorloge:
        return EtatHorloge(date=horloge.aujourdhui(), imposee=horloge.date_imposee is not None)

    @routeur.get("", summary="Consulter la date du jour vue par l'application")
    def consulter() -> EtatHorloge:
        return etat()

    @routeur.put("", summary="Régler la date du jour", response_model_exclude_none=True,
                 description="Fige la date puis applique aussitôt les effets du temps qui passe "
                             "(démarrages, retards, annulations). La réponse indique ce qui a changé.")
    def regler(reglage: ReglageHorloge) -> RapportActualisationResponse:
        assert reglage.date is not None  # garanti par la validation
        horloge.regler_sur(reglage.date)
        return RapportActualisationResponse.depuis(actualisation.actualiser())

    @routeur.delete("", summary="Revenir à la vraie date du jour")
    def reinitialiser() -> EtatHorloge:
        horloge.reinitialiser()
        return etat()

    return routeur
