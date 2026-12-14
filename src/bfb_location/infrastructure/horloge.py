"""Adaptateurs de sortie du port ``Horloge``.

C'est l'illustration la plus simple de l'intérêt des ports : le métier ne sait pas laquelle des
deux horloges il utilise.
"""

from __future__ import annotations

from datetime import date, datetime
from zoneinfo import ZoneInfo

from bfb_location.application.ports.sortie import Horloge


class HorlogeSysteme(Horloge):
    """L'horloge « normale », qui donne la vraie date du jour.

    La date est calculée dans le fuseau horaire de l'entreprise et non dans celui du serveur :
    un serveur réglé sur l'heure universelle (cas courant dans le cloud) croirait sinon, entre
    minuit et 2 h du matin à Paris, que l'on est encore la veille.
    """

    def __init__(self, fuseau: ZoneInfo) -> None:
        self._fuseau = fuseau

    def aujourdhui(self) -> date:
        return datetime.now(self._fuseau).date()


class HorlogeReglable(Horloge):
    """Une horloge que l'on peut régler, pour la démonstration et les tests.

    Elle permet de « voyager dans le temps » : on avance la date de quelques jours et l'on
    observe les retards et les annulations, sans attendre réellement. Elle n'est utilisée que si
    le paramètre ``horloge_reglable`` est activé (profil ``demo``) ; sinon, c'est
    ``HorlogeSysteme`` qui est utilisée.
    """

    def __init__(self, fuseau: ZoneInfo) -> None:
        self._fuseau = fuseau
        # Date imposée, ou None pour suivre la vraie date. Lue et écrite par plusieurs fils
        # d'exécution : une simple affectation d'attribut est atomique en Python.
        self._date_imposee: date | None = None

    def aujourdhui(self) -> date:
        imposee = self._date_imposee
        return imposee if imposee is not None else datetime.now(self._fuseau).date()

    def regler_sur(self, jour: date) -> None:
        """Fige l'horloge sur la date indiquée."""
        self._date_imposee = jour

    def reinitialiser(self) -> None:
        """Revient à la vraie date du jour."""
        self._date_imposee = None

    @property
    def date_imposee(self) -> date | None:
        """La date imposée, s'il y en a une."""
        return self._date_imposee
