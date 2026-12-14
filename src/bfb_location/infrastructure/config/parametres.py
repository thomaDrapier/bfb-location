"""Paramètres de l'application.

Les valeurs par défaut conviennent à un usage normal. Le profil ``demo`` en change certaines
(base jetable, jeu de données, horloge réglable), et chaque paramètre peut être imposé par une
variable d'environnement ``BFB_…``, prioritaire sur tout le reste.

=====================================  ==============================  ===========================================
Variable d'environnement               Défaut                          Rôle
=====================================  ==============================  ===========================================
``BFB_BASE_DE_DONNEES``                ``sqlite:///data/bfb-location.db``  adresse de la base (SQLAlchemy) ; vide = base jetable
``BFB_FUSEAU_HORAIRE``                 ``Europe/Paris``                fuseau utilisé pour savoir « quel jour on est »
``BFB_ACTUALISATION_PLANIFIEE``        ``true``                        passage automatique chaque nuit
``BFB_ACTUALISATION_HEURE``            ``00:05``                       heure de ce passage
``BFB_HORLOGE_REGLABLE``               ``false``                       horloge réglable par l'API (profil ``demo``)
``BFB_DEMO_JEU_DE_DONNEES``            ``false``                       données d'exemple au démarrage (profil ``demo``)
=====================================  ==============================  ===========================================
"""

from __future__ import annotations

import os
from collections.abc import Mapping
from dataclasses import dataclass, replace
from datetime import time

PROFILS = ("defaut", "demo")

BASE_PAR_DEFAUT = "sqlite:///data/bfb-location.db"
"""SQLite en mode fichier : aucune installation, et les données survivent à un redémarrage.
Passer à PostgreSQL = changer cette adresse (et installer le pilote), pas le code métier."""


@dataclass(frozen=True)
class Parametres:
    base_de_donnees: str | None = BASE_PAR_DEFAUT
    """Adresse SQLAlchemy de la base. ``None`` : base jetable, créée vide au démarrage et supprimée à l'arrêt."""
    fuseau_horaire: str = "Europe/Paris"
    """Fuseau horaire de l'entreprise : sert à savoir « quel jour on est »."""
    actualisation_planifiee: bool = True
    """Passage quotidien du traitement « le temps qui passe »."""
    actualisation_heure: time = time(0, 5)
    """Heure de ce passage (dans le fuseau de l'entreprise) : 00 h 05."""
    horloge_reglable: bool = False
    """``True`` : horloge réglable par l'API de démonstration (``PUT /api/v1/demo/horloge``)."""
    demo_jeu_de_donnees: bool = False
    """``True`` : charge quelques clients, véhicules et contrats d'exemple au démarrage."""

    @classmethod
    def pour_profil(cls, profil: str = "defaut", environnement: Mapping[str, str] | None = None) -> Parametres:
        """Paramètres du profil demandé, complétés par les variables d'environnement ``BFB_…``."""
        if profil not in PROFILS:
            raise ValueError(f"Profil inconnu : « {profil} ». Profils possibles : {', '.join(PROFILS)}.")
        parametres = cls()
        if profil == "demo":
            # Base jetable : on repart d'un jeu de données propre à chaque démarrage.
            # Jeu de données d'exemple + horloge réglable pour simuler le temps qui passe.
            parametres = replace(parametres, base_de_donnees=None, demo_jeu_de_donnees=True, horloge_reglable=True)
        return parametres._completer_par(os.environ if environnement is None else environnement)

    def _completer_par(self, env: Mapping[str, str]) -> Parametres:
        valeurs: dict[str, object] = {}
        if "BFB_BASE_DE_DONNEES" in env:
            valeurs["base_de_donnees"] = env["BFB_BASE_DE_DONNEES"].strip() or None
        if "BFB_FUSEAU_HORAIRE" in env:
            valeurs["fuseau_horaire"] = env["BFB_FUSEAU_HORAIRE"]
        if "BFB_ACTUALISATION_PLANIFIEE" in env:
            valeurs["actualisation_planifiee"] = _booleen("BFB_ACTUALISATION_PLANIFIEE", env)
        if "BFB_ACTUALISATION_HEURE" in env:
            valeurs["actualisation_heure"] = time.fromisoformat(env["BFB_ACTUALISATION_HEURE"])
        if "BFB_HORLOGE_REGLABLE" in env:
            valeurs["horloge_reglable"] = _booleen("BFB_HORLOGE_REGLABLE", env)
        if "BFB_DEMO_JEU_DE_DONNEES" in env:
            valeurs["demo_jeu_de_donnees"] = _booleen("BFB_DEMO_JEU_DE_DONNEES", env)
        return replace(self, **valeurs)  # type: ignore[arg-type]


def _booleen(nom: str, env: Mapping[str, str]) -> bool:
    valeur = env[nom].strip().lower()
    if valeur in ("true", "1", "oui", "yes"):
        return True
    if valeur in ("false", "0", "non", "no"):
        return False
    raise ValueError(f"{nom} doit valoir true ou false (valeur reçue : « {env[nom]} »).")
