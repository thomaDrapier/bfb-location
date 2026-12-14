from datetime import time

import pytest

from bfb_location.infrastructure.config.parametres import BASE_PAR_DEFAUT, Parametres


def test_le_profil_par_defaut_utilise_une_base_durable_et_la_vraie_horloge():
    p = Parametres.pour_profil("defaut", environnement={})

    assert p.base_de_donnees == BASE_PAR_DEFAUT
    assert p.fuseau_horaire == "Europe/Paris"
    assert p.actualisation_planifiee
    assert p.actualisation_heure == time(0, 5)
    assert not p.horloge_reglable
    assert not p.demo_jeu_de_donnees


def test_le_profil_de_demonstration_utilise_une_base_jetable_un_jeu_de_donnees_et_une_horloge_reglable():
    p = Parametres.pour_profil("demo", environnement={})

    assert p.base_de_donnees is None
    assert p.demo_jeu_de_donnees
    assert p.horloge_reglable


def test_les_variables_d_environnement_completent_le_profil():
    p = Parametres.pour_profil("defaut", environnement={
        "BFB_BASE_DE_DONNEES": "sqlite:///autre.db",
        "BFB_ACTUALISATION_PLANIFIEE": "false",
        "BFB_ACTUALISATION_HEURE": "02:30",
        "BFB_HORLOGE_REGLABLE": "oui",
    })

    assert p.base_de_donnees == "sqlite:///autre.db"
    assert not p.actualisation_planifiee
    assert p.actualisation_heure == time(2, 30)
    assert p.horloge_reglable


def test_un_profil_inconnu_ou_un_booleen_illisible_est_refuse():
    with pytest.raises(ValueError, match="Profil inconnu"):
        Parametres.pour_profil("production", environnement={})
    with pytest.raises(ValueError, match="BFB_HORLOGE_REGLABLE"):
        Parametres.pour_profil("defaut", environnement={"BFB_HORLOGE_REGLABLE": "peut-être"})
