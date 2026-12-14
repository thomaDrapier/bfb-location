from datetime import date, timedelta

import pytest

from bfb_location.domain.client import ClientId
from bfb_location.domain.commun import DonneeInvalideException, RegleMetierException
from bfb_location.domain.contrat import Contrat, ContratId, EtatContrat, Periode
from bfb_location.domain.vehicule import VehiculeId

EN_ATTENTE, EN_COURS, TERMINE, EN_RETARD, ANNULE = (EtatContrat.EN_ATTENTE, EtatContrat.EN_COURS, EtatContrat.TERMINE,
                                                    EtatContrat.EN_RETARD, EtatContrat.ANNULE)

AUJOURDHUI = date(2026, 12, 1)
CLIENT = ClientId.generer()
VEHICULE = VehiculeId.generer()


def periode(debut: int, fin: int) -> Periode:
    return Periode(date(2026, 12, debut), date(2026, 12, fin))


def le(jour: int) -> date:
    return date(2026, 12, jour)


def contrat_du_10_au_15() -> Contrat:
    """Contrat du 10 au 15 décembre, créé le 1er."""
    return Contrat.creer(CLIENT, VEHICULE, periode(10, 15), AUJOURDHUI)


def contrat_dans_l_etat(etat: EtatContrat) -> Contrat:
    """Fabrique un contrat directement dans l'état voulu, comme s'il sortait de la base."""
    return Contrat.reconstituer(ContratId.generer(), CLIENT, VEHICULE, periode(10, 15), etat, None, None)


# ---------------------------------------------------------------------------------------- création

def test_un_nouveau_contrat_est_en_attente():
    contrat = contrat_du_10_au_15()

    assert contrat.etat is EN_ATTENTE
    assert contrat.id is not None
    assert contrat.date_retour_effective is None
    assert contrat.motif_cloture is None


def test_un_contrat_peut_commencer_aujourd_hui():
    contrat = Contrat.creer(CLIENT, VEHICULE, Periode(AUJOURDHUI, AUJOURDHUI + timedelta(days=2)), AUJOURDHUI)

    assert contrat.doit_demarrer_au(AUJOURDHUI)


def test_un_contrat_ne_peut_pas_commencer_dans_le_passe():
    hier = Periode(AUJOURDHUI - timedelta(days=1), AUJOURDHUI + timedelta(days=2))

    with pytest.raises(DonneeInvalideException) as erreur:
        Contrat.creer(CLIENT, VEHICULE, hier, AUJOURDHUI)
    assert erreur.value.code == "CONTRAT_DANS_LE_PASSE"


# ---------------------------------------------------------------------------------------- machine à états

TRANSITIONS_AUTORISEES = {
    EN_ATTENTE: {EN_COURS, ANNULE},
    EN_COURS: {EN_RETARD, TERMINE},
    EN_RETARD: {TERMINE},
    TERMINE: set(),
    ANNULE: set(),
}
"""La table de vérité complète : pour chaque état de départ, les seuls états d'arrivée autorisés."""


@pytest.mark.parametrize("depart", list(EtatContrat))
def test_seules_les_transitions_prevues_sont_autorisees(depart):
    for arrivee in EtatContrat:
        assert depart.peut_passer_a(arrivee) is (arrivee in TRANSITIONS_AUTORISEES[depart]), f"{depart} -> {arrivee}"


def test_deroulement_normal_en_attente_puis_en_cours_puis_termine():
    contrat = contrat_du_10_au_15()

    contrat.demarrer()
    assert contrat.etat is EN_COURS

    contrat.terminer(le(15))
    assert contrat.etat is TERMINE
    assert contrat.date_retour_effective == le(15)


def test_deroulement_avec_retard_en_cours_puis_en_retard_puis_termine():
    contrat = contrat_du_10_au_15()
    contrat.demarrer()

    contrat.marquer_en_retard()
    assert contrat.etat is EN_RETARD

    contrat.terminer(le(18))
    assert contrat.etat is TERMINE
    assert contrat.date_retour_effective == le(18)


def test_un_contrat_en_attente_peut_etre_annule_avec_un_motif():
    contrat = contrat_du_10_au_15()

    contrat.annuler("  Changement de programme  ")

    assert contrat.etat is ANNULE
    assert contrat.motif_cloture == "Changement de programme"


@pytest.mark.parametrize("etat", [EN_COURS, EN_RETARD, TERMINE, ANNULE])
def test_un_contrat_deja_demarre_ou_clos_ne_peut_plus_etre_annule(etat):
    contrat = contrat_dans_l_etat(etat)

    with pytest.raises(RegleMetierException) as erreur:
        contrat.annuler("trop tard")
    assert erreur.value.code == "TRANSITION_CONTRAT_INTERDITE"
    assert contrat.etat is etat


@pytest.mark.parametrize("etat", [EN_ATTENTE, TERMINE, ANNULE])
def test_on_ne_peut_restituer_qu_un_vehicule_reellement_parti(etat):
    contrat = contrat_dans_l_etat(etat)

    with pytest.raises(RegleMetierException):
        contrat.terminer(le(12))
    assert contrat.date_retour_effective is None


# ---------------------------------------------------------------------------------------- le temps qui passe

def test_un_contrat_en_attente_doit_demarrer_a_partir_de_sa_date_de_debut():
    contrat = contrat_du_10_au_15()

    assert not contrat.doit_demarrer_au(le(9))
    assert contrat.doit_demarrer_au(le(10))
    assert contrat.doit_demarrer_au(le(11))


def test_un_contrat_en_cours_est_en_retard_a_partir_du_lendemain_de_sa_date_de_fin():
    contrat = contrat_du_10_au_15()
    contrat.demarrer()

    # Le 15, dernier jour prévu, le client est encore dans les temps.
    assert not contrat.est_en_retard_au(le(15))
    assert contrat.est_en_retard_au(le(16))


def test_seul_un_contrat_en_cours_peut_etre_detecte_en_retard():
    assert not contrat_dans_l_etat(EN_ATTENTE).est_en_retard_au(le(20))
    assert not contrat_dans_l_etat(TERMINE).est_en_retard_au(le(20))
    assert not contrat_dans_l_etat(EN_RETARD).est_en_retard_au(le(20))


# ---------------------------------------------------------------------------------------- occupation du véhicule

@pytest.mark.parametrize("etat", [EN_ATTENTE, EN_COURS, EN_RETARD])
def test_un_contrat_actif_occupe_le_vehicule_sur_sa_periode(etat):
    contrat = contrat_dans_l_etat(etat)

    assert contrat.occupe_le_vehicule_sur(periode(14, 20), le(12))
    assert not contrat.occupe_le_vehicule_sur(periode(1, 9), le(12))


@pytest.mark.parametrize("etat", [TERMINE, ANNULE])
def test_un_contrat_termine_ou_annule_n_occupe_plus_le_vehicule(etat):
    assert not contrat_dans_l_etat(etat).occupe_le_vehicule_sur(periode(10, 15), le(12))


def test_un_contrat_en_retard_occupe_le_vehicule_jusqu_a_aujourd_hui_inclus():
    en_retard = contrat_dans_l_etat(EN_RETARD)  # devait finir le 15, nous sommes le 20

    # Louer du 18 au 22 est impossible : le véhicule n'est toujours pas revenu.
    assert en_retard.occupe_le_vehicule_sur(periode(18, 22), le(20))
    # Louer à partir de demain reste possible : on parie sur le retour du véhicule
    # (et si le retard dure, le nouveau contrat sera annulé le jour venu).
    assert not en_retard.occupe_le_vehicule_sur(periode(21, 25), le(20))
