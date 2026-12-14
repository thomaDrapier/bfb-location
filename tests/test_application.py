"""L'application démarre, dans sa configuration normale comme dans celle de démonstration."""

from collections.abc import Iterator

import pytest
from fastapi.testclient import TestClient

from bfb_location.domain.contrat import EtatContrat, FiltreContrats
from bfb_location.domain.vehicule import EtatVehicule
from bfb_location.infrastructure.config.application import creer_application
from bfb_location.infrastructure.config.parametres import Parametres
from bfb_location.infrastructure.horloge import HorlogeSysteme


@pytest.fixture(scope="module")
def normale(tmp_path_factory) -> Iterator[TestClient]:
    """Configuration normale ; seule la base est placée dans un dossier temporaire."""
    base = tmp_path_factory.mktemp("config-normale") / "bfb.db"
    parametres = Parametres.pour_profil("defaut", environnement={"BFB_BASE_DE_DONNEES": f"sqlite:///{base}"})
    with TestClient(creer_application(parametres)) as http:
        yield http


@pytest.fixture(scope="module")
def demo() -> Iterator[TestClient]:
    with TestClient(creer_application(Parametres.pour_profil("demo", environnement={}))) as http:
        yield http


# ---------------------------------------------------------------------------------------- configuration normale

def test_l_application_demarre_et_se_declare_en_bonne_sante(normale):
    reponse = normale.get("/health")

    assert reponse.status_code == 200
    assert reponse.json() == {"status": "UP"}


def test_en_configuration_normale_l_horloge_est_la_vraie_et_ne_peut_pas_etre_reglee(normale):
    assert isinstance(normale.app.state.contexte.horloge, HorlogeSysteme)

    # L'outil de « voyage dans le temps » n'existe pas hors du profil de démonstration.
    assert normale.get("/api/v1/demo/horloge").status_code == 404


def test_la_documentation_de_l_api_est_generee(normale):
    reponse = normale.get("/openapi.json")

    assert reponse.status_code == 200
    chemins = reponse.json()["paths"]
    assert "/api/v1/clients" in chemins
    assert "/api/v1/vehicules/{id}/panne" in chemins
    assert "/api/v1/contrats/{id}/restitution" in chemins
    assert normale.get("/docs").status_code == 200


# ---------------------------------------------------------------------------------------- profil de démonstration

def test_le_jeu_de_donnees_de_demonstration_est_charge(demo):
    c = demo.app.state.contexte

    assert len(c.clients.lister()) == 3
    assert len(c.vehicules.lister()) == 4
    assert len(c.contrats.rechercher(FiltreContrats.aucun())) == 4
    # Le contrat qui commence aujourd'hui a démarré : sa voiture est en location.
    assert len(c.contrats.rechercher(FiltreContrats(etat=EtatContrat.EN_COURS))) == 1
    assert len(c.vehicules.lister(EtatVehicule.EN_LOCATION)) == 1


def test_l_horloge_de_demonstration_est_disponible(demo):
    reponse = demo.get("/api/v1/demo/horloge")

    assert reponse.status_code == 200
    assert reponse.json()["imposee"] is False
