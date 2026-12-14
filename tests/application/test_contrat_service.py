from types import SimpleNamespace

import pytest

from bfb_location.application.ports.entree import DemandeDeLocation
from bfb_location.application.services.contrat import MOTIF_ANNULATION_PAR_DEFAUT
from bfb_location.domain.client import ClientId
from bfb_location.domain.commun import (ConflitException, DonneeInvalideException, IntrouvableException,
                                        RegleMetierException)
from bfb_location.domain.contrat import EtatContrat, FiltreContrats
from bfb_location.domain.vehicule import EtatVehicule, VehiculeId

from . import scenario
from .scenario import jour


@pytest.fixture
def p(s):
    """Deux clients et deux véhicules déjà enregistrés."""
    return SimpleNamespace(marie=s.clients.creer(scenario.marie()), karim=s.clients.creer(scenario.karim()),
                           clio=s.vehicules.creer(scenario.clio()), peugeot=s.vehicules.creer(scenario.peugeot()))


def ids(objets):
    return [o.id for o in objets]


# ---------------------------------------------------------------------------------------- création

def test_une_reservation_future_cree_un_contrat_en_attente_et_laisse_le_vehicule_au_parc(s, p):
    contrat = s.louer(p.marie, p.clio, 5, 8)

    assert contrat.etat is EtatContrat.EN_ATTENTE
    assert contrat.client_id == p.marie.id
    assert contrat.vehicule_id == p.clio.id
    assert s.etat_de(p.clio) is EtatVehicule.DISPONIBLE


def test_une_location_qui_commence_aujourd_hui_demarre_immediatement(s, p):
    contrat = s.louer(p.marie, p.clio, 0, 3)

    assert contrat.etat is EtatContrat.EN_COURS
    assert s.etat_de(contrat) is EtatContrat.EN_COURS
    assert s.etat_de(p.clio) is EtatVehicule.EN_LOCATION


# Règle : « un véhicule ne peut être loué que par un seul client sur une période donnée ».
def test_un_vehicule_ne_peut_pas_etre_loue_par_deux_clients_sur_la_meme_periode(s, p):
    s.louer(p.marie, p.clio, 5, 8)

    with pytest.raises(ConflitException) as erreur:
        s.louer(p.karim, p.clio, 8, 10)
    assert erreur.value.code == "VEHICULE_DEJA_LOUE"
    assert len(s.contrats.rechercher(FiltreContrats.aucun())) == 1


def test_un_vehicule_peut_etre_reserve_le_lendemain_de_la_fin_d_un_autre_contrat(s, p):
    s.louer(p.marie, p.clio, 5, 8)

    suivant = s.louer(p.karim, p.clio, 9, 10)

    assert suivant.etat is EtatContrat.EN_ATTENTE


# Règle : « un client peut louer plusieurs véhicules sur la même période ».
def test_un_client_peut_louer_plusieurs_vehicules_sur_la_meme_periode(s, p):
    s.louer(p.marie, p.clio, 5, 8)

    second = s.louer(p.marie, p.peugeot, 5, 8)

    assert second.etat is EtatContrat.EN_ATTENTE
    assert len(s.contrats.rechercher(FiltreContrats(client_id=p.marie.id))) == 2


# Règle : « les véhicules réputés en panne ne peuvent pas être loués ».
def test_un_vehicule_en_panne_ne_peut_pas_etre_loue(s, p):
    s.vehicules.declarer_en_panne(p.clio.id)

    with pytest.raises(RegleMetierException) as erreur:
        s.louer(p.marie, p.clio, 5, 8)
    assert erreur.value.code == "VEHICULE_EN_PANNE"


def test_un_vehicule_repare_peut_de_nouveau_etre_loue(s, p):
    s.vehicules.declarer_en_panne(p.clio.id)
    s.vehicules.remettre_en_service(p.clio.id)

    assert s.louer(p.marie, p.clio, 5, 8).etat is EtatContrat.EN_ATTENTE


def test_une_location_dans_le_passe_est_refusee(s, p):
    with pytest.raises(DonneeInvalideException) as erreur:
        s.louer(p.marie, p.clio, -2, 3)
    assert erreur.value.code == "CONTRAT_DANS_LE_PASSE"


def test_une_date_de_fin_anterieure_au_debut_est_refusee(s, p):
    with pytest.raises(DonneeInvalideException) as erreur:
        s.louer(p.marie, p.clio, 8, 5)
    assert erreur.value.code == "PERIODE_INVALIDE"


def test_un_client_ou_un_vehicule_inconnu_est_signale(s, p):
    client_inconnu = DemandeDeLocation(ClientId.generer(), p.clio.id, jour(5), jour(8))
    vehicule_inconnu = DemandeDeLocation(p.marie.id, VehiculeId.generer(), jour(5), jour(8))

    with pytest.raises(IntrouvableException) as erreur:
        s.contrats.creer(client_inconnu)
    assert erreur.value.code == "CLIENT_INTROUVABLE"
    with pytest.raises(IntrouvableException) as erreur:
        s.contrats.creer(vehicule_inconnu)
    assert erreur.value.code == "VEHICULE_INTROUVABLE"


# ---------------------------------------------------------------------------------------- annulation

def test_annuler_un_contrat_en_attente_libere_la_periode(s, p):
    contrat = s.louer(p.marie, p.clio, 5, 8)

    annule = s.contrats.annuler(contrat.id)

    assert annule.etat is EtatContrat.ANNULE
    assert annule.motif_cloture == MOTIF_ANNULATION_PAR_DEFAUT
    # La période est de nouveau libre pour un autre client.
    assert s.louer(p.karim, p.clio, 5, 8).etat is EtatContrat.EN_ATTENTE


def test_un_contrat_en_cours_ne_peut_pas_etre_annule(s, p):
    en_cours = s.louer(p.marie, p.clio, 0, 3)

    with pytest.raises(RegleMetierException) as erreur:
        s.contrats.annuler(en_cours.id, "trop tard")
    assert erreur.value.code == "TRANSITION_CONTRAT_INTERDITE"


# ---------------------------------------------------------------------------------------- restitution

def test_la_restitution_termine_le_contrat_et_rend_le_vehicule_disponible(s, p):
    contrat = s.louer(p.marie, p.clio, 0, 3)
    s.horloge.avancer_de(2)

    termine = s.contrats.restituer(contrat.id)

    assert termine.etat is EtatContrat.TERMINE
    assert termine.date_retour_effective == jour(2)
    assert s.etat_de(p.clio) is EtatVehicule.DISPONIBLE


def test_un_vehicule_rendu_en_avance_peut_etre_reloue_des_le_lendemain(s, p):
    contrat = s.louer(p.marie, p.clio, 0, 10)
    s.horloge.avancer_de(2)
    s.contrats.restituer(contrat.id)

    # Le contrat de Marie courait jusqu'à J+10, mais le véhicule est revenu à J+2.
    suivant = s.contrats.creer(DemandeDeLocation(p.karim.id, p.clio.id, jour(3), jour(6)))

    assert suivant.etat is EtatContrat.EN_ATTENTE


def test_on_ne_peut_pas_restituer_un_vehicule_qui_n_est_pas_encore_parti(s, p):
    en_attente = s.louer(p.marie, p.clio, 5, 8)

    with pytest.raises(RegleMetierException):
        s.contrats.restituer(en_attente.id)
    assert s.etat_de(en_attente) is EtatContrat.EN_ATTENTE


# ---------------------------------------------------------------------------------------- recherche

def test_les_contrats_se_filtrent_par_etat_client_et_vehicule(s, p):
    en_cours = s.louer(p.marie, p.clio, 0, 3)
    en_attente = s.louer(p.karim, p.peugeot, 5, 8)

    assert ids(s.contrats.rechercher(FiltreContrats(etat=EtatContrat.EN_COURS))) == [en_cours.id]
    assert ids(s.contrats.rechercher(FiltreContrats(client_id=p.karim.id))) == [en_attente.id]
    assert ids(s.contrats.rechercher(FiltreContrats(vehicule_id=p.clio.id))) == [en_cours.id]
    assert s.contrats.rechercher(FiltreContrats(EtatContrat.ANNULE, p.marie.id, p.clio.id)) == []
