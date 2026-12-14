from datetime import date

import pytest

from bfb_location.application.ports.entree import DonneesVehicule
from bfb_location.domain.commun import ConflitException, IntrouvableException, RegleMetierException
from bfb_location.domain.contrat import EtatContrat, Periode
from bfb_location.domain.vehicule import EtatVehicule, Motorisation, VehiculeId

from . import scenario
from .scenario import jour


def ids(objets):
    return [o.id for o in objets]


# Règle : « un véhicule doit être unique (par son numéro d'immatriculation) ».
def test_deux_vehicules_ne_peuvent_pas_avoir_la_meme_immatriculation(s):
    s.vehicules.creer(scenario.clio())
    meme_plaque = DonneesVehicule("Citroën", "C3", Motorisation.DIESEL, "Noir", "ab 123 cd", date(2024, 1, 1))

    with pytest.raises(ConflitException) as erreur:
        s.vehicules.creer(meme_plaque)
    assert erreur.value.code == "IMMATRICULATION_DEJA_UTILISEE"
    assert len(s.vehicules.lister()) == 1


def test_la_fiche_d_un_vehicule_peut_etre_modifiee_sans_toucher_a_son_etat(s):
    clio = s.vehicules.creer(scenario.clio())
    repeinte = DonneesVehicule("Renault", "Clio", Motorisation.ESSENCE, "Vert", "AB-123-CD", date(2023, 6, 15))

    modifiee = s.vehicules.modifier(clio.id, repeinte)

    assert modifiee.couleur == "Vert"
    assert modifiee.etat is EtatVehicule.DISPONIBLE


def test_une_modification_ne_peut_pas_reprendre_la_plaque_d_un_autre_vehicule(s):
    s.vehicules.creer(scenario.clio())
    peugeot = s.vehicules.creer(scenario.peugeot())
    plaque_de_la_clio = DonneesVehicule("Peugeot", "308", Motorisation.DIESEL, "Gris", "AB-123-CD", date(2022, 3, 1))

    with pytest.raises(ConflitException):
        s.vehicules.modifier(peugeot.id, plaque_de_la_clio)


def test_les_vehicules_peuvent_etre_filtres_par_etat(s):
    clio = s.vehicules.creer(scenario.clio())
    s.vehicules.creer(scenario.peugeot())
    s.vehicules.declarer_en_panne(clio.id)

    assert ids(s.vehicules.lister(EtatVehicule.EN_PANNE)) == [clio.id]
    assert len(s.vehicules.lister(EtatVehicule.DISPONIBLE)) == 1
    assert len(s.vehicules.lister()) == 2


# Règle : « si un véhicule est déclaré en panne, les contrats associés qui seraient en attente
# doivent être annulés automatiquement ».
def test_une_panne_annule_tous_les_contrats_en_attente_du_vehicule(s):
    marie = s.clients.creer(scenario.marie())
    karim = s.clients.creer(scenario.karim())
    clio = s.vehicules.creer(scenario.clio())
    premier = s.louer(marie, clio, 3, 5)
    second = s.louer(karim, clio, 10, 12)

    resultat = s.vehicules.declarer_en_panne(clio.id)

    assert resultat.vehicule.etat is EtatVehicule.EN_PANNE
    assert ids(resultat.contrats_annules) == [premier.id, second.id]
    assert resultat.contrats_interrompus == []
    assert s.etat_de(clio) is EtatVehicule.EN_PANNE
    assert s.etat_de(premier) is EtatContrat.ANNULE
    assert s.etat_de(second) is EtatContrat.ANNULE
    assert "panne" in s.contrats.trouver(premier.id).motif_cloture


def test_une_panne_ne_touche_pas_aux_contrats_des_autres_vehicules(s):
    marie = s.clients.creer(scenario.marie())
    clio = s.vehicules.creer(scenario.clio())
    peugeot = s.vehicules.creer(scenario.peugeot())
    sur_la_peugeot = s.louer(marie, peugeot, 3, 5)

    s.vehicules.declarer_en_panne(clio.id)

    assert s.etat_de(sur_la_peugeot) is EtatContrat.EN_ATTENTE


# Règle proposée : une panne pendant la location clôture le contrat en cours.
def test_une_panne_pendant_la_location_cloture_le_contrat_en_cours_et_annule_les_suivants(s):
    marie = s.clients.creer(scenario.marie())
    karim = s.clients.creer(scenario.karim())
    clio = s.vehicules.creer(scenario.clio())
    en_cours = s.louer(marie, clio, 0, 4)     # démarre aujourd'hui
    suivant = s.louer(karim, clio, 6, 9)
    s.horloge.avancer_de(2)

    resultat = s.vehicules.declarer_en_panne(clio.id)

    assert ids(resultat.contrats_interrompus) == [en_cours.id]
    assert ids(resultat.contrats_annules) == [suivant.id]
    cloture = s.contrats.trouver(en_cours.id)
    assert cloture.etat is EtatContrat.TERMINE
    assert cloture.date_retour_effective == jour(2)
    assert "panne" in cloture.motif_cloture


def test_un_vehicule_repare_redevient_disponible_mais_les_contrats_annules_le_restent(s):
    marie = s.clients.creer(scenario.marie())
    clio = s.vehicules.creer(scenario.clio())
    contrat = s.louer(marie, clio, 3, 5)
    s.vehicules.declarer_en_panne(clio.id)

    repare = s.vehicules.remettre_en_service(clio.id)

    assert repare.etat is EtatVehicule.DISPONIBLE
    assert s.etat_de(contrat) is EtatContrat.ANNULE


def test_la_recherche_de_disponibilites_ecarte_les_vehicules_en_panne_ou_deja_reserves(s):
    marie = s.clients.creer(scenario.marie())
    clio = s.vehicules.creer(scenario.clio())
    peugeot = s.vehicules.creer(scenario.peugeot())
    yaris = s.vehicules.creer(DonneesVehicule("Toyota", "Yaris", Motorisation.HYBRIDE, "Rouge", "MN-012-OP",
                                              date(2024, 9, 5)))
    s.louer(marie, clio, 5, 8)
    s.vehicules.declarer_en_panne(peugeot.id)

    chevauchante = Periode(jour(7), jour(10))
    libre = Periode(jour(9), jour(12))

    assert ids(s.vehicules.lister_louables(chevauchante)) == [yaris.id]
    assert set(ids(s.vehicules.lister_louables(libre))) == {clio.id, yaris.id}


def test_un_vehicule_qui_a_des_contrats_ne_peut_pas_etre_supprime(s):
    marie = s.clients.creer(scenario.marie())
    clio = s.vehicules.creer(scenario.clio())
    s.louer(marie, clio, 5, 8)

    with pytest.raises(RegleMetierException) as erreur:
        s.vehicules.supprimer(clio.id)
    assert erreur.value.code == "VEHICULE_AVEC_CONTRATS"


def test_un_vehicule_sans_contrat_peut_etre_supprime(s):
    clio = s.vehicules.creer(scenario.clio())

    s.vehicules.supprimer(clio.id)

    assert s.vehicules.lister() == []


def test_un_vehicule_inconnu_est_signale(s):
    with pytest.raises(IntrouvableException) as erreur:
        s.vehicules.declarer_en_panne(VehiculeId.generer())
    assert erreur.value.code == "VEHICULE_INTROUVABLE"
