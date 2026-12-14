"""Adaptateur d'entrée : c'est le calendrier (et non un utilisateur) qui déclenche ici un cas d'usage.

Deux déclencheurs :

- chaque nuit, peu après minuit (heure de Paris), puisque les contrats se gèrent à la journée ;
- à chaque démarrage de l'application, pour rattraper les nuits où elle était arrêtée.

Le planificateur ne contient aucune règle : il se contente d'appeler le port d'entrée,
exactement comme le ferait un contrôleur REST.
"""

from __future__ import annotations

import logging
import threading
from collections.abc import Callable
from datetime import datetime, time, timedelta
from zoneinfo import ZoneInfo

from bfb_location.application.ports.entree import ActualisationContratsUseCase

journal = logging.getLogger(__name__)

VERIFICATION_MAX_SECONDES = 60.0
"""On ne dort jamais plus d'une minute d'affilée : le planificateur rattrape ainsi une mise en
veille de la machine ou un changement d'heure sans dériver."""


def prochain_passage(maintenant: datetime, heure: time) -> datetime:
    """Le prochain instant, strictement après ``maintenant``, où il est ``heure`` dans le fuseau de ``maintenant``."""
    candidat = datetime.combine(maintenant.date(), heure, tzinfo=maintenant.tzinfo)
    if candidat <= maintenant:
        candidat = datetime.combine(maintenant.date() + timedelta(days=1), heure, tzinfo=maintenant.tzinfo)
    return candidat


class PlanificateurActualisation:

    def __init__(self, actualisation: ActualisationContratsUseCase, heure: time, fuseau: ZoneInfo,
                 maintenant: Callable[[ZoneInfo], datetime] = datetime.now) -> None:
        self._actualisation = actualisation
        self._heure = heure
        self._fuseau = fuseau
        self._maintenant = maintenant
        self._arret = threading.Event()
        self._fil: threading.Thread | None = None

    def demarrer(self) -> None:
        """Rattrape immédiatement le retard éventuel, puis lance le passage quotidien en arrière-plan."""
        self.actualiser("démarrage de l'application")
        self._fil = threading.Thread(target=self._boucle, name="planificateur-actualisation", daemon=True)
        self._fil.start()

    def arreter(self) -> None:
        self._arret.set()
        if self._fil is not None:
            self._fil.join(timeout=5)

    def _boucle(self) -> None:
        while not self._arret.is_set():
            echeance = prochain_passage(self._maintenant(self._fuseau), self._heure)
            while (reste := (echeance - self._maintenant(self._fuseau)).total_seconds()) > 0:
                if self._arret.wait(min(reste, VERIFICATION_MAX_SECONDES)):
                    return
            self.actualiser("planification nocturne")

    def actualiser(self, declencheur: str) -> None:
        try:
            rapport = self._actualisation.actualiser()
            journal.info("Actualisation des contrats (%s) au %s : %d démarré(s), %d en retard, %d annulé(s).",
                         declencheur, rapport.date, len(rapport.demarres), len(rapport.passes_en_retard),
                         len(rapport.annules))
        except Exception:
            # On ne laisse pas l'erreur arrêter le planificateur : le traitement est idempotent,
            # il rattrapera tout au prochain passage (ou via POST /api/v1/contrats/actualisation).
            journal.exception("Échec de l'actualisation des contrats (%s).", declencheur)
