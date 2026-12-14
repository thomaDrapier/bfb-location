"""Les deux règles centrales du sujet, vérifiées sans base de données."""

from datetime import date

import pytest

from bfb_location.domain import disponibilite
from bfb_location.domain.client import ClientId
from bfb_location.domain.commun import ConflitException, RegleMetierException
from bfb_location.domain.contrat import Contrat, Periode
from bfb_location.domain.vehicule import Immatriculation, Motorisation, Vehicule

AUJOURDHUI = date(2026, 12, 1)


@pytest.fixture
def clio() -> Vehicule:
    return Vehicule.creer("Renault", "Clio", Motorisation.ESSENCE, "Bleu", Immatriculation("AB-123-CD"),
                          date(2023, 6, 15), AUJOURDHUI)


def periode(debut: int, fin: int) -> Periode:
    return Periode(date(2026, 12, debut), date(2026, 12, fin))


def contrat(vehicule: Vehicule, debut: int, fin: int) -> Contrat:
    return Contrat.creer(ClientId.generer(), vehicule.id, periode(debut, fin), AUJOURDHUI)


def test_un_vehicule_sans_contrat_est_louable(clio):
    disponibilite.verifier(clio, periode(10, 15), [], AUJOURDHUI)
    assert disponibilite.est_louable(clio, periode(10, 15), [], AUJOURDHUI)


def test_un_vehicule_en_panne_ne_peut_pas_etre_loue(clio):
    clio.declarer_en_panne()

    with pytest.raises(RegleMetierException) as erreur:
        disponibilite.verifier(clio, periode(10, 15), [], AUJOURDHUI)
    assert erreur.value.code == "VEHICULE_EN_PANNE"
    assert not disponibilite.est_louable(clio, periode(10, 15), [], AUJOURDHUI)


def test_un_vehicule_ne_peut_pas_etre_loue_deux_fois_sur_des_periodes_qui_se_chevauchent(clio):
    existants = [contrat(clio, 10, 15)]

    with pytest.raises(ConflitException) as erreur:
        disponibilite.verifier(clio, periode(14, 20), existants, AUJOURDHUI)
    assert erreur.value.code == "VEHICULE_DEJA_LOUE"
    assert not disponibilite.est_louable(clio, periode(14, 20), existants, AUJOURDHUI)


def test_un_vehicule_peut_etre_loue_juste_apres_un_autre_contrat(clio):
    disponibilite.verifier(clio, periode(16, 20), [contrat(clio, 10, 15)], AUJOURDHUI)


def test_un_contrat_annule_libere_la_periode(clio):
    annule = contrat(clio, 10, 15)
    annule.annuler("Changement de programme")

    disponibilite.verifier(clio, periode(10, 15), [annule], AUJOURDHUI)


def test_un_vehicule_peut_etre_reserve_entre_deux_contrats(clio):
    existants = [contrat(clio, 5, 9), contrat(clio, 15, 20)]

    assert disponibilite.est_louable(clio, periode(10, 14), existants, AUJOURDHUI)
    assert not disponibilite.est_louable(clio, periode(9, 14), existants, AUJOURDHUI)
    assert not disponibilite.est_louable(clio, periode(10, 15), existants, AUJOURDHUI)
