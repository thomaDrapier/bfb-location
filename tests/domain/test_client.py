"""Tests unitaires du domaine : du Python pur, sans serveur ni base de données (quelques millisecondes)."""

from datetime import date, timedelta

import pytest

from bfb_location.domain.client import Adresse, Client, NumeroPermis
from bfb_location.domain.commun import DonneeInvalideException

AUJOURDHUI = date(2026, 11, 10)
ADRESSE = Adresse("12 rue de la Paix", "75002", "Paris", "France")
PERMIS = NumeroPermis("12AB34567")


def il_y_a(annees: int) -> date:
    return AUJOURDHUI.replace(year=AUJOURDHUI.year - annees)


# ---------------------------------------------------------------------------------------- client

def test_un_client_valide_est_cree_avec_un_identifiant():
    client = Client.creer("Dupont", "Marie", date(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI)

    assert client.id is not None
    assert client.nom == "Dupont"
    assert client.prenom == "Marie"
    assert client.numero_permis.valeur == "12AB34567"
    assert client.adresse.ville == "Paris"


def test_les_espaces_superflus_sont_retires_du_nom_et_du_prenom():
    client = Client.creer("  Dupont   Martin ", " Marie ", date(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI)

    assert client.nom == "Dupont Martin"
    assert client.prenom == "Marie"


def test_l_identite_est_comparee_sans_tenir_compte_de_la_casse_des_accents_ni_des_tirets():
    a = Client.creer("DUPONT-MARTIN", "Hélène", date(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI)
    b = Client.creer("dupont martin", "helene", date(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI)

    assert a.nom_normalise == b.nom_normalise == "dupont martin"
    assert a.prenom_normalise == b.prenom_normalise == "helene"


def test_un_nom_vide_est_refuse():
    with pytest.raises(DonneeInvalideException, match="Le nom est obligatoire"):
        Client.creer("  ", "Marie", date(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI)


def test_une_date_de_naissance_dans_le_futur_est_refusee():
    with pytest.raises(DonneeInvalideException, match="futur"):
        Client.creer("Dupont", "Marie", AUJOURDHUI + timedelta(days=1), PERMIS, ADRESSE, AUJOURDHUI)


def test_un_client_mineur_est_refuse():
    dix_sept_ans_et_onze_mois = il_y_a(18) + timedelta(days=1)

    with pytest.raises(DonneeInvalideException, match="18 ans") as erreur:
        Client.creer("Dupont", "Léo", dix_sept_ans_et_onze_mois, PERMIS, ADRESSE, AUJOURDHUI)
    assert erreur.value.code == "CLIENT_MINEUR"


def test_un_client_est_accepte_le_jour_de_ses_18_ans():
    client = Client.creer("Dupont", "Léo", il_y_a(18), PERMIS, ADRESSE, AUJOURDHUI)

    assert client.date_naissance == il_y_a(18)


def test_une_modification_invalide_ne_change_rien_au_client():
    client = Client.creer("Dupont", "Marie", date(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI)

    with pytest.raises(DonneeInvalideException):
        client.modifier("Durand", "", date(1990, 4, 12), PERMIS, ADRESSE, AUJOURDHUI)

    # Le nom n'a pas été modifié alors qu'il était valide : la modification est « tout ou rien ».
    assert client.nom == "Dupont"


def test_l_adresse_prend_la_france_comme_pays_par_defaut():
    assert Adresse("1 rue A", "69001", "Lyon", None).pays == "France"


def test_une_adresse_sans_ville_est_refusee():
    with pytest.raises(DonneeInvalideException, match="La ville"):
        Adresse("1 rue A", "69001", " ", "France")


# ---------------------------------------------------------------------------------------- numéro de permis

@pytest.mark.parametrize("saisie", ["12AB34567", "12 ab 34567", "12-AB-34567", " 12.ab.34567 "])
def test_les_differentes_saisies_d_un_meme_permis_donnent_le_meme_numero(saisie):
    assert NumeroPermis(saisie) == NumeroPermis("12AB34567")


@pytest.mark.parametrize("saisie", ["", "   ", "1234", "12AB!4567", "123456789012345678901", None])
def test_un_numero_vide_absent_trop_court_trop_long_ou_avec_des_symboles_est_refuse(saisie):
    with pytest.raises(DonneeInvalideException):
        NumeroPermis(saisie)
