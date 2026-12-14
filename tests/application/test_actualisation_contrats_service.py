"""« Le temps qui passe » : grâce au port Horloge, on simule des jours entiers en une ligne
(``s.horloge.avancer_de(3)``) au lieu d'attendre réellement."""

from types import SimpleNamespace

import pytest

from bfb_location.application.services.actualisation import MOTIF_VEHICULE_NON_RESTITUE
from bfb_location.domain.contrat import EtatContrat
from bfb_location.domain.vehicule import EtatVehicule

from . import scenario
from .scenario import jour


@pytest.fixture
def p(s):
    return SimpleNamespace(marie=s.clients.creer(scenario.marie()), karim=s.clients.creer(scenario.karim()),
                           clio=s.vehicules.creer(scenario.clio()))


def ids(objets):
    return [o.id for o in objets]


def test_rien_ne_change_tant_qu_aucune_date_n_est_atteinte(s, p):
    contrat = s.louer(p.marie, p.clio, 5, 8)
    s.horloge.avancer_de(4)

    rapport = s.actualisation.actualiser()

    assert not rapport.a_change_quelque_chose()
    assert s.etat_de(contrat) is EtatContrat.EN_ATTENTE


def test_un_contrat_en_attente_demarre_le_jour_de_sa_date_de_debut(s, p):
    contrat = s.louer(p.marie, p.clio, 5, 8)
    s.horloge.avancer_de(5)

    rapport = s.actualisation.actualiser()

    assert rapport.date == jour(5)
    assert ids(rapport.demarres) == [contrat.id]
    assert s.etat_de(contrat) is EtatContrat.EN_COURS
    assert s.etat_de(p.clio) is EtatVehicule.EN_LOCATION


# Règle : « si un client ne ramène pas le véhicule avant la date de fin du contrat,
# le contrat doit passer au statut en retard ».
def test_un_contrat_non_restitue_passe_en_retard_le_lendemain_de_sa_date_de_fin(s, p):
    contrat = s.louer(p.marie, p.clio, 0, 3)

    s.horloge.avancer_de(3)  # dernier jour prévu : pas encore en retard
    assert s.actualisation.actualiser().passes_en_retard == []
    assert s.etat_de(contrat) is EtatContrat.EN_COURS

    s.horloge.avancer_de(1)  # lendemain : en retard
    rapport = s.actualisation.actualiser()

    assert ids(rapport.passes_en_retard) == [contrat.id]
    assert s.etat_de(contrat) is EtatContrat.EN_RETARD
    assert s.etat_de(p.clio) is EtatVehicule.EN_LOCATION


def test_un_contrat_restitue_a_temps_ne_passe_jamais_en_retard(s, p):
    contrat = s.louer(p.marie, p.clio, 0, 3)
    s.horloge.avancer_de(3)
    s.contrats.restituer(contrat.id)
    s.horloge.avancer_de(5)

    rapport = s.actualisation.actualiser()

    assert rapport.passes_en_retard == []
    assert s.etat_de(contrat) is EtatContrat.TERMINE


# Règle : « si ce retard s'éternise et empêche le démarrage du contrat suivant,
# celui-ci doit passer au statut annulé ».
def test_un_retard_qui_empeche_le_contrat_suivant_de_demarrer_l_annule(s, p):
    de_marie = s.louer(p.marie, p.clio, 0, 3)
    de_karim = s.louer(p.karim, p.clio, 6, 9)

    # J+4 et J+5 : Marie est en retard, mais le contrat de Karim n'a pas encore commencé : il reste en attente.
    s.horloge.avancer_de(5)
    s.actualisation.actualiser()
    assert s.etat_de(de_marie) is EtatContrat.EN_RETARD
    assert s.etat_de(de_karim) is EtatContrat.EN_ATTENTE

    # J+6 : le contrat de Karim devrait démarrer, mais la Clio n'est pas revenue.
    s.horloge.avancer_de(1)
    rapport = s.actualisation.actualiser()

    assert ids(rapport.annules) == [de_karim.id]
    annule = s.contrats.trouver(de_karim.id)
    assert annule.etat is EtatContrat.ANNULE
    assert annule.motif_cloture == MOTIF_VEHICULE_NON_RESTITUE
    assert s.etat_de(de_marie) is EtatContrat.EN_RETARD


def test_un_retard_resorbe_a_temps_n_annule_pas_le_contrat_suivant(s, p):
    de_marie = s.louer(p.marie, p.clio, 0, 3)
    de_karim = s.louer(p.karim, p.clio, 6, 9)

    s.horloge.avancer_de(5)
    s.actualisation.actualiser()        # Marie est en retard…
    s.contrats.restituer(de_marie.id)   # … mais elle rend la Clio à J+5.

    s.horloge.avancer_de(1)
    rapport = s.actualisation.actualiser()

    assert rapport.annules == []
    assert ids(rapport.demarres) == [de_karim.id]
    assert s.etat_de(de_karim) is EtatContrat.EN_COURS


def test_le_jour_meme_ou_le_premier_contrat_devient_en_retard_le_suivant_est_annule(s, p):
    de_marie = s.louer(p.marie, p.clio, 0, 3)
    de_karim = s.louer(p.karim, p.clio, 4, 7)   # enchaîne dès le lendemain

    s.horloge.avancer_de(4)
    rapport = s.actualisation.actualiser()

    assert ids(rapport.passes_en_retard) == [de_marie.id]
    assert ids(rapport.annules) == [de_karim.id]


def test_relancer_le_traitement_le_meme_jour_ne_change_rien_de_plus(s, p):
    s.louer(p.marie, p.clio, 0, 3)
    s.louer(p.karim, p.clio, 4, 7)
    s.horloge.avancer_de(4)
    s.actualisation.actualiser()

    second_passage = s.actualisation.actualiser()

    assert not second_passage.a_change_quelque_chose()


def test_apres_plusieurs_jours_d_arret_le_traitement_rattrape_tout_en_un_seul_passage(s, p):
    # L'application est « arrêtée » pendant 12 jours : aucun passage quotidien.
    premier = s.louer(p.marie, p.clio, 2, 4)
    second = s.louer(p.karim, p.clio, 6, 8)
    s.horloge.avancer_de(12)

    rapport = s.actualisation.actualiser()

    # Le premier contrat démarre (le véhicule était au parc), puis est aussitôt constaté en retard ;
    # le second ne peut donc pas démarrer : il est annulé.
    assert ids(rapport.demarres) == [premier.id]
    assert ids(rapport.passes_en_retard) == [premier.id]
    assert ids(rapport.annules) == [second.id]
    assert s.etat_de(premier) is EtatContrat.EN_RETARD
    assert s.etat_de(second) is EtatContrat.ANNULE


def test_les_contrats_de_vehicules_differents_sont_traites_independamment(s, p):
    peugeot = s.vehicules.creer(scenario.peugeot())
    sur_la_clio = s.louer(p.marie, p.clio, 0, 3)
    sur_la_peugeot = s.louer(p.karim, peugeot, 4, 7)
    s.horloge.avancer_de(4)

    s.actualisation.actualiser()

    # Le retard de Marie sur la Clio ne gêne pas Karim, qui a réservé la Peugeot.
    assert s.etat_de(sur_la_clio) is EtatContrat.EN_RETARD
    assert s.etat_de(sur_la_peugeot) is EtatContrat.EN_COURS
