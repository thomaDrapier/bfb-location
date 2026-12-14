"""La table de correspondance entre les erreurs et les codes HTTP, vérifiée sans démarrer le serveur."""

import pytest

from bfb_location.domain.commun import (ConflitException, DomaineException, DonneeInvalideException,
                                        IntrouvableException, RegleMetierException)
from bfb_location.infrastructure.erreurs_donnees import ConflitDeDonnees, ModificationConcurrente
from bfb_location.infrastructure.web import erreurs

CODES_HTTP = {
    DonneeInvalideException: 400,
    IntrouvableException: 404,
    ConflitException: 409,
    RegleMetierException: 422,
}


@pytest.mark.parametrize(("famille", "statut"), CODES_HTTP.items())
def test_chaque_famille_d_erreur_metier_a_son_code_http(famille, statut):
    erreur = famille("x") if famille is DonneeInvalideException else famille("C", "x")

    assert erreurs.erreur_metier(erreur).statut == statut


def test_aucune_famille_d_erreur_metier_n_est_oubliee():
    # Si l'on ajoute une famille d'erreurs sans lui donner de code HTTP, ce test le signale.
    assert set(DomaineException.__subclasses__()) == set(CODES_HTTP)


def test_le_code_et_le_message_de_l_erreur_metier_sont_transmis():
    probleme = erreurs.erreur_metier(RegleMetierException("VEHICULE_EN_PANNE", "Le véhicule est en panne."))

    assert probleme.detail == "Le véhicule est en panne."
    assert probleme.code == "VEHICULE_EN_PANNE"


def test_une_contrainte_de_la_base_violee_donne_un_conflit():
    probleme = erreurs.contrainte_violee(ConflitDeDonnees("doublon"))

    assert probleme.statut == 409
    assert probleme.code == "CONFLIT_DE_DONNEES"


def test_une_modification_concurrente_donne_un_conflit_a_rejouer():
    probleme = erreurs.modification_concurrente(ModificationConcurrente("version périmée"))

    assert probleme.statut == 409
    assert probleme.code == "MODIFICATION_CONCURRENTE"


def test_une_erreur_inattendue_ne_laisse_fuir_aucun_detail_technique():
    probleme = erreurs.erreur_inattendue(
        RuntimeError("AttributeError dans bfb_location.Secret, mot de passe = 1234"))

    assert probleme.statut == 500
    assert probleme.code == "ERREUR_INTERNE"
    for indiscretion in ("Secret", "1234", "AttributeError"):
        assert indiscretion not in probleme.detail
