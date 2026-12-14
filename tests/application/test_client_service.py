from datetime import date

import pytest

from bfb_location.application.ports.entree import DonneesClient
from bfb_location.domain.client import ClientId
from bfb_location.domain.commun import ConflitException, IntrouvableException, RegleMetierException

from . import scenario


def test_un_client_cree_est_retrouve_par_son_identifiant(s):
    marie = s.clients.creer(scenario.marie())

    assert s.clients.trouver(marie.id).nom == "Dupont"
    assert len(s.clients.lister()) == 1


# Règle : « un client doit être unique (par son nom, son prénom et sa date de naissance) ».
def test_deux_clients_de_meme_nom_prenom_et_date_de_naissance_sont_refuses(s):
    s.clients.creer(scenario.marie())
    homonyme = DonneesClient("DUPONT", "marie", date(1990, 4, 12), "99ZZ99999",
                             "1 rue Ailleurs", "13001", "Marseille", "France")

    with pytest.raises(ConflitException) as erreur:
        s.clients.creer(homonyme)
    assert erreur.value.code == "CLIENT_DEJA_EXISTANT"
    assert len(s.clients.lister()) == 1


def test_un_homonyme_ne_a_une_autre_date_est_accepte(s):
    s.clients.creer(scenario.marie())
    homonyme = DonneesClient("Dupont", "Marie", date(1991, 4, 12), "99ZZ99999",
                             "1 rue Ailleurs", "13001", "Marseille", "France")

    s.clients.creer(homonyme)

    assert len(s.clients.lister()) == 2


# Règle : « deux clients distincts ne peuvent pas avoir le même numéro de permis ».
def test_deux_clients_ne_peuvent_pas_avoir_le_meme_numero_de_permis(s):
    s.clients.creer(scenario.marie())
    autre = DonneesClient("Durand", "Paul", date(1980, 1, 1), "12 ab 34567",
                          "1 rue Ailleurs", "13001", "Marseille", "France")

    with pytest.raises(ConflitException) as erreur:
        s.clients.creer(autre)
    assert erreur.value.code == "PERMIS_DEJA_ATTRIBUE"


def test_un_client_peut_etre_modifie_sans_entrer_en_conflit_avec_lui_meme(s):
    marie = s.clients.creer(scenario.marie())
    demenagement = DonneesClient("Dupont", "Marie", date(1990, 4, 12), "12AB34567",
                                 "8 cours Mirabeau", "13100", "Aix-en-Provence", "France")

    modifie = s.clients.modifier(marie.id, demenagement)

    assert modifie.adresse.ville == "Aix-en-Provence"
    assert s.clients.trouver(marie.id).adresse.ville == "Aix-en-Provence"


def test_une_modification_ne_peut_pas_creer_de_doublon(s):
    s.clients.creer(scenario.marie())
    karim = s.clients.creer(scenario.karim())
    usurpation = DonneesClient("Benali", "Karim", date(1985, 11, 3), "12AB34567",
                               "5 avenue Jean Jaurès", "69007", "Lyon", "France")

    with pytest.raises(ConflitException) as erreur:
        s.clients.modifier(karim.id, usurpation)
    assert erreur.value.code == "PERMIS_DEJA_ATTRIBUE"
    # L'ancien numéro de permis est conservé.
    assert s.clients.trouver(karim.id).numero_permis.valeur == "98ZX76543"


def test_un_client_inconnu_est_signale(s):
    with pytest.raises(IntrouvableException) as erreur:
        s.clients.trouver(ClientId.generer())
    assert erreur.value.code == "CLIENT_INTROUVABLE"


def test_un_client_sans_contrat_peut_etre_supprime(s):
    marie = s.clients.creer(scenario.marie())

    s.clients.supprimer(marie.id)

    assert s.clients.lister() == []


def test_un_client_qui_a_des_contrats_ne_peut_pas_etre_supprime(s):
    marie = s.clients.creer(scenario.marie())
    clio = s.vehicules.creer(scenario.clio())
    s.louer(marie, clio, 5, 8)

    with pytest.raises(RegleMetierException) as erreur:
        s.clients.supprimer(marie.id)
    assert erreur.value.code == "CLIENT_AVEC_CONTRATS"
    assert len(s.clients.lister()) == 1
