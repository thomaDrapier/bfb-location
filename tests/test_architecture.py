"""L'architecture hexagonale n'est pas qu'un schéma : ses règles sont vérifiées à chaque lancement
des tests. Si quelqu'un ajoute par mégarde un import FastAPI dans le domaine, ou fait appeler la
base de données par une route, les tests échouent.

::

    infrastructure ──▶ application ──▶ domain
    (FastAPI, SQLAlchemy)  (cas d'usage, ports)  (règles métier, Python pur)

Les dépendances sont lues dans le code source (instructions ``import``), sans rien exécuter.
"""

from __future__ import annotations

import ast
import sys
from functools import cache
from pathlib import Path

import pytest

import bfb_location

RACINE = Path(bfb_location.__file__).parent
BIBLIOTHEQUE_STANDARD = sys.stdlib_module_names | {"__future__"}


def _nom_de_module(fichier: Path) -> str:
    parties = fichier.relative_to(RACINE.parent).with_suffix("").parts
    return ".".join(parties[:-1] if parties[-1] == "__init__" else parties)


@cache
def dependances() -> dict[str, frozenset[str]]:
    """Pour chaque module de l'application, l'ensemble des noms qu'il importe (en chemin absolu)."""
    resultat = {}
    for fichier in sorted(RACINE.rglob("*.py")):
        module = _nom_de_module(fichier)
        paquet = module if fichier.name == "__init__.py" else module.rpartition(".")[0]
        importes: set[str] = set()
        for noeud in ast.walk(ast.parse(fichier.read_text(encoding="utf-8"))):
            if isinstance(noeud, ast.Import):
                importes.update(alias.name for alias in noeud.names)
            elif isinstance(noeud, ast.ImportFrom):
                if noeud.level:  # import relatif : on le rend absolu
                    base = paquet.rsplit(".", noeud.level - 1)[0] if noeud.level > 1 else paquet
                    origine = f"{base}.{noeud.module}" if noeud.module else base
                else:
                    origine = noeud.module or ""
                importes.update(f"{origine}.{alias.name}" for alias in noeud.names)
        resultat[module] = frozenset(importes)
    return resultat


def dans(nom: str, *paquets: str) -> bool:
    return any(nom == p or nom.startswith(p + ".") for p in paquets)


def est_standard(nom: str) -> bool:
    return nom.split(".")[0] in BIBLIOTHEQUE_STANDARD


def modules(*paquets: str, sauf: tuple[str, ...] = ()) -> list[str]:
    choisis = [m for m in dependances() if dans(m, *paquets) and not dans(m, *sauf)]
    assert choisis, f"aucun module dans {paquets} : la règle ne vérifierait rien"
    return choisis


def violations(sujets: list[str], interdit) -> list[str]:  # type: ignore[no-untyped-def]
    return [f"{m} importe {d}" for m in sujets for d in sorted(dependances()[m]) if interdit(d)]


DOMAINE = "bfb_location.domain"
APPLICATION = "bfb_location.application"
SERVICES = "bfb_location.application.services"
INFRASTRUCTURE = "bfb_location.infrastructure"
ADAPTATEURS_D_ENTREE = (f"{INFRASTRUCTURE}.web", f"{INFRASTRUCTURE}.planification", f"{INFRASTRUCTURE}.demo")


def test_le_domaine_ne_depend_que_de_lui_meme_et_du_langage_python():
    # Le domaine porte les règles métier : il ne doit connaître ni FastAPI, ni SQLAlchemy, ni HTTP.
    assert violations(modules(DOMAINE), lambda d: not (dans(d, DOMAINE) or est_standard(d))) == []


def test_l_application_ne_depend_que_du_domaine_et_du_langage_python():
    # Les cas d'usage orchestrent le domaine à travers des ports, sans aucune technologie.
    assert violations(modules(APPLICATION),
                      lambda d: not (dans(d, APPLICATION, DOMAINE) or est_standard(d))) == []


def test_rien_ne_depend_de_l_infrastructure_sauf_elle_meme():
    # Les dépendances pointent toujours vers l'intérieur de l'hexagone.
    # Seul le lanceur (``python -m bfb_location``) démarre l'application assemblée.
    sujets = modules("bfb_location", sauf=(INFRASTRUCTURE, "bfb_location.__main__"))
    assert violations(sujets, lambda d: dans(d, INFRASTRUCTURE)) == []


def test_les_adaptateurs_d_entree_passent_par_les_ports_et_non_par_les_services():
    # Une route ne connaît que l'interface du cas d'usage, pas sa réalisation.
    assert violations(modules(*ADAPTATEURS_D_ENTREE), lambda d: dans(d, SERVICES)) == []


def test_l_api_rest_ne_touche_jamais_directement_a_la_base_de_donnees():
    # Toute lecture ou écriture passe par un cas d'usage.
    assert violations(modules(*ADAPTATEURS_D_ENTREE),
                      lambda d: dans(d, f"{INFRASTRUCTURE}.persistance", "sqlalchemy", "sqlite3")) == []


def test_la_persistance_ignore_tout_du_web():
    # Deux adaptateurs ne se connaissent pas : ils ne se parlent qu'à travers l'hexagone.
    assert violations(modules(f"{INFRASTRUCTURE}.persistance"),
                      lambda d: dans(d, f"{INFRASTRUCTURE}.web", "fastapi", "starlette", "pydantic")) == []


def test_seule_la_configuration_instancie_les_services_applicatifs():
    # L'assemblage (et l'ajout des transactions) se fait en un seul endroit.
    sujets = modules(INFRASTRUCTURE, sauf=(f"{INFRASTRUCTURE}.config",))
    assert violations(sujets, lambda d: dans(d, SERVICES)) == []


@pytest.mark.parametrize("module", ["bfb_location.domain.contrat", "bfb_location.infrastructure.web.contrats"])
def test_la_lecture_des_imports_fonctionne(module):
    # Garde-fou : un analyseur qui ne trouverait aucun import rendrait les règles ci-dessus muettes.
    assert any(dans(d, DOMAINE) for d in dependances()[module])
