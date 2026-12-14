"""Socle des tests d'intégration de l'API.

Ici, tout est réel : l'application complète démarre, les requêtes HTTP traversent les routes, les
cas d'usage, SQLAlchemy et une vraie base SQLite (fichier temporaire, créée par les migrations).
Seul le réseau est simulé (``TestClient``). Chaque test repart d'une base vide, au 1er décembre 2026.
"""

from __future__ import annotations

from collections.abc import Iterator
from datetime import date, timedelta
from typing import Any

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import text

from bfb_location.infrastructure.config.application import creer_application
from bfb_location.infrastructure.config.assemblage import Contexte
from bfb_location.infrastructure.config.parametres import Parametres

JOUR_J = date(2026, 12, 1)


def jour(n: int) -> str:
    """Jour J + n jours, au format attendu par l'API (AAAA-MM-JJ)."""
    return (JOUR_J + timedelta(days=n)).isoformat()


def json_client(nom: str, prenom: str, date_naissance: str, numero_permis: str) -> dict[str, Any]:
    return {"nom": nom, "prenom": prenom, "dateNaissance": date_naissance, "numeroPermis": numero_permis,
            "adresse": {"rue": "12 rue de la Paix", "codePostal": "75002", "ville": "Paris"}}


def json_vehicule(marque: str, modele: str, immatriculation: str, motorisation: str = "ESSENCE") -> dict[str, Any]:
    return {"marque": marque, "modele": modele, "motorisation": motorisation, "couleur": "Bleu",
            "immatriculation": immatriculation, "dateAcquisition": "2023-06-15"}


def json_contrat(client_id: str, vehicule_id: str, date_debut: str, date_fin: str) -> dict[str, Any]:
    return {"clientId": client_id, "vehiculeId": vehicule_id, "dateDebut": date_debut, "dateFin": date_fin}


class Api:
    """Petites aides pour écrire les tests d'API dans la langue du métier."""

    def __init__(self, http: TestClient, contexte: Contexte) -> None:
        self.http = http
        self.contexte = contexte

    @property
    def horloge(self):  # type: ignore[no-untyped-def]
        return self.contexte.horloge

    def creer_client(self, nom: str, prenom: str, date_naissance: str, numero_permis: str) -> str:
        """Crée un client et renvoie son identifiant."""
        return self._creer("/api/v1/clients", json_client(nom, prenom, date_naissance, numero_permis))

    def creer_vehicule(self, marque: str, modele: str, immatriculation: str) -> str:
        """Crée un véhicule et renvoie son identifiant."""
        return self._creer("/api/v1/vehicules", json_vehicule(marque, modele, immatriculation))

    def creer_contrat(self, client_id: str, vehicule_id: str, debut: int, fin: int) -> str:
        """Crée un contrat de J+debut à J+fin et renvoie son identifiant."""
        return self._creer("/api/v1/contrats", json_contrat(client_id, vehicule_id, jour(debut), jour(fin)))

    def aller_au_jour(self, n: int) -> dict[str, Any]:
        """Règle l'horloge de démonstration sur J+n : l'API applique aussitôt les effets du temps qui passe."""
        reponse = self.http.put("/api/v1/demo/horloge", json={"date": jour(n)})
        assert reponse.status_code == 200, reponse.text
        return reponse.json()

    def _creer(self, url: str, corps: dict[str, Any]) -> str:
        reponse = self.http.post(url, json=corps)
        assert reponse.status_code == 201, reponse.text
        return reponse.json()["id"]


@pytest.fixture(scope="session")
def application() -> Iterator[tuple[TestClient, Contexte]]:
    """Une seule application pour toute la session de tests : elle démarre une fois, et chaque test vide les tables."""
    parametres = Parametres(base_de_donnees=None, horloge_reglable=True, actualisation_planifiee=False)
    app = creer_application(parametres)
    with TestClient(app) as http:
        yield http, app.state.contexte


@pytest.fixture
def api(application: tuple[TestClient, Contexte]) -> Api:
    http, contexte = application
    with contexte.moteur.begin() as connexion:
        for table in ("contrat", "vehicule", "client"):
            connexion.execute(text(f"DELETE FROM {table}"))
    contexte.horloge.regler_sur(JOUR_J)
    return Api(http, contexte)
