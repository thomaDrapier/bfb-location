from datetime import date, timedelta

import pytest

from bfb_location.domain.commun import DonneeInvalideException, RegleMetierException
from bfb_location.domain.vehicule import EtatVehicule, Immatriculation, Motorisation, Vehicule

AUJOURDHUI = date(2026, 11, 10)


def clio() -> Vehicule:
    return Vehicule.creer("Renault", "Clio", Motorisation.ESSENCE, "Bleu", Immatriculation("AB-123-CD"),
                          date(2023, 6, 15), AUJOURDHUI)


# ---------------------------------------------------------------------------------------- véhicule

def test_un_nouveau_vehicule_est_disponible():
    assert clio().etat is EtatVehicule.DISPONIBLE


def test_une_date_d_acquisition_dans_le_futur_est_refusee():
    with pytest.raises(DonneeInvalideException, match="futur"):
        Vehicule.creer("Renault", "Clio", Motorisation.ESSENCE, "Bleu", Immatriculation("AB-123-CD"),
                       AUJOURDHUI + timedelta(days=1), AUJOURDHUI)


def test_une_marque_vide_est_refusee():
    with pytest.raises(DonneeInvalideException, match="La marque"):
        Vehicule.creer(" ", "Clio", Motorisation.ESSENCE, "Bleu", Immatriculation("AB-123-CD"), AUJOURDHUI, AUJOURDHUI)


def test_un_vehicule_part_en_location_puis_revient_au_parc():
    vehicule = clio()

    vehicule.partir_en_location()
    assert vehicule.etat is EtatVehicule.EN_LOCATION

    vehicule.revenir_de_location()
    assert vehicule.etat is EtatVehicule.DISPONIBLE


def test_un_vehicule_deja_en_location_ne_peut_pas_repartir():
    vehicule = clio()
    vehicule.partir_en_location()

    with pytest.raises(RegleMetierException) as erreur:
        vehicule.partir_en_location()
    assert erreur.value.code == "VEHICULE_INDISPONIBLE"


def test_un_vehicule_en_panne_ne_peut_pas_partir_en_location():
    vehicule = clio()
    vehicule.declarer_en_panne()

    with pytest.raises(RegleMetierException):
        vehicule.partir_en_location()


def test_une_panne_peut_etre_declaree_au_parc_comme_en_location():
    au_parc = clio()
    au_parc.declarer_en_panne()
    assert au_parc.est_en_panne

    en_location = clio()
    en_location.partir_en_location()
    en_location.declarer_en_panne()
    assert en_location.est_en_panne


def test_une_panne_ne_peut_pas_etre_declaree_deux_fois():
    vehicule = clio()
    vehicule.declarer_en_panne()

    with pytest.raises(RegleMetierException) as erreur:
        vehicule.declarer_en_panne()
    assert erreur.value.code == "VEHICULE_DEJA_EN_PANNE"


def test_un_vehicule_repare_redevient_disponible():
    vehicule = clio()
    vehicule.declarer_en_panne()

    vehicule.remettre_en_service()

    assert vehicule.est_disponible


def test_seul_un_vehicule_en_panne_peut_etre_remis_en_service():
    with pytest.raises(RegleMetierException) as erreur:
        clio().remettre_en_service()
    assert erreur.value.code == "VEHICULE_PAS_EN_PANNE"


def test_seul_un_vehicule_en_location_peut_revenir_de_location():
    with pytest.raises(RegleMetierException) as erreur:
        clio().revenir_de_location()
    assert erreur.value.code == "VEHICULE_PAS_EN_LOCATION"


# ---------------------------------------------------------------------------------------- immatriculation

@pytest.mark.parametrize("saisie", ["AB-123-CD", "ab123cd", "AB 123 CD", " ab-123-cd "])
def test_une_plaque_francaise_est_toujours_reecrite_avec_ses_tirets(saisie):
    assert Immatriculation(saisie).valeur == "AB-123-CD"


def test_une_ancienne_plaque_ou_une_plaque_etrangere_est_acceptee_sans_separateurs():
    assert Immatriculation("1234 ab 75").valeur == "1234AB75"


def test_deux_saisies_de_la_meme_plaque_sont_egales():
    assert Immatriculation("ab123cd") == Immatriculation("AB-123-CD")


@pytest.mark.parametrize("saisie", ["", "  ", "A", "AB-123-CD-EF-456-GH", "AB*123", None])
def test_une_plaque_vide_trop_courte_trop_longue_ou_avec_des_symboles_est_refusee(saisie):
    with pytest.raises(DonneeInvalideException):
        Immatriculation(saisie)
