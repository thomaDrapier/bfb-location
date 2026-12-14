from datetime import date

import pytest

from bfb_location.domain.commun import DonneeInvalideException
from bfb_location.domain.contrat import Periode


def decembre(debut: int, fin: int) -> Periode:
    return Periode(date(2026, 12, debut), date(2026, 12, fin))


# La période de référence va du 10 au 15 décembre ; on la compare à toutes les situations possibles.
@pytest.mark.parametrize(("debut", "fin", "attendu"), [
    (1, 9, False),    # entièrement avant
    (1, 10, True),    # se termine le jour où l'autre commence : un jour commun
    (8, 12, True),    # à cheval sur le début
    (10, 15, True),   # identique
    (11, 14, True),   # à l'intérieur
    (5, 20, True),    # englobante
    (13, 18, True),   # à cheval sur la fin
    (15, 20, True),   # commence le jour où l'autre se termine : un jour commun
    (16, 20, False),  # entièrement après
])
def test_chevauchement_avec_la_periode_du_10_au_15(debut, fin, attendu):
    reference = decembre(10, 15)
    autre = decembre(debut, fin)

    assert reference.chevauche(autre) is attendu
    # Le chevauchement est symétrique.
    assert autre.chevauche(reference) is attendu


def test_une_periode_d_un_seul_jour_est_valide():
    assert decembre(10, 10).nombre_de_jours() == 1


def test_la_duree_compte_les_deux_bornes():
    assert decembre(1, 3).nombre_de_jours() == 3


def test_une_fin_avant_le_debut_est_refusee():
    with pytest.raises(DonneeInvalideException) as erreur:
        decembre(15, 10)
    assert erreur.value.code == "PERIODE_INVALIDE"


def test_les_dates_sont_obligatoires():
    with pytest.raises(DonneeInvalideException):
        Periode(None, date(2026, 12, 1))  # type: ignore[arg-type]
    with pytest.raises(DonneeInvalideException):
        Periode(date(2026, 12, 1), None)  # type: ignore[arg-type]


def test_contient_inclut_les_deux_bornes():
    periode = decembre(10, 15)

    assert periode.contient(date(2026, 12, 10))
    assert periode.contient(date(2026, 12, 15))
    assert not periode.contient(date(2026, 12, 9))
    assert not periode.contient(date(2026, 12, 16))
