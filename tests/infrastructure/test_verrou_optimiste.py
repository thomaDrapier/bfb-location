"""Verrou optimiste : une opération qui a lu un contrat ne peut pas l'écraser si, entre sa lecture
et son écriture, une autre opération l'a modifié. La colonne ``version`` sert de témoin.

Avec SQLite, deux transactions d'écriture ne peuvent pas se chevaucher (chaque cas d'usage pose
le verrou d'écriture dès son début) : la situation ne peut donc pas se produire entre deux cas
d'usage. Le verrou optimiste reste un second filet, indispensable sur une base qui autorise les
écritures simultanées (PostgreSQL). Pour le vérifier, on simule l'« autre opération » par une
écriture SQL directe, glissée entre la lecture et l'écriture de l'opération lente.
"""

from datetime import date, timedelta

import pytest
from sqlalchemy import text

from bfb_location.application.ports.entree import DemandeDeLocation, DonneesClient, DonneesVehicule
from bfb_location.domain.contrat import EtatContrat
from bfb_location.domain.vehicule import Motorisation
from bfb_location.infrastructure.erreurs_donnees import ModificationConcurrente
from bfb_location.infrastructure.persistance.depots import ContratRepositorySql

from .conftest import JOUR_J


@pytest.fixture
def contrat_id(api):
    c = api.contexte
    marie = c.clients.creer(DonneesClient("Dupont", "Marie", date(1990, 4, 12), "12AB34567",
                                          "12 rue de la Paix", "75002", "Paris", "France"))
    clio = c.vehicules.creer(DonneesVehicule("Renault", "Clio", Motorisation.ESSENCE, "Bleu", "AB-123-CD",
                                             date(2023, 6, 15)))
    return c.contrats.creer(DemandeDeLocation(marie.id, clio.id, JOUR_J + timedelta(days=5),
                                              JOUR_J + timedelta(days=8))).id


def version_de(api, contrat_id) -> int:
    with api.contexte.moteur.connect() as connexion:
        return connexion.execute(text("SELECT version FROM contrat WHERE id = :id"), {"id": str(contrat_id)}).scalar()


def test_une_ecriture_fondee_sur_une_lecture_perimee_est_refusee(api, contrat_id):
    transactions = api.contexte.transactions
    depot = ContratRepositorySql(transactions)
    version_initiale = version_de(api, contrat_id)

    with pytest.raises(ModificationConcurrente):
        with transactions.transaction() as session:
            # 1. L'opération lente lit le contrat : il est EN_ATTENTE.
            lu = depot.trouver_par_id(contrat_id)
            # 2. Pendant ce temps, une autre écriture annule ce contrat (et incrémente sa version).
            session.execute(text("UPDATE contrat SET etat = 'ANNULE', version = version + 1 WHERE id = :id"),
                            {"id": str(contrat_id)})
            # 3. L'opération lente veut démarrer le contrat, sur la foi de ce qu'elle avait lu.
            lu.demarrer()
            depot.enregistrer(lu)

    # L'écriture périmée n'a rien écrasé : le contrat n'a pas démarré.
    assert api.contexte.contrats.trouver(contrat_id).etat is EtatContrat.EN_ATTENTE
    assert version_de(api, contrat_id) == version_initiale


def test_chaque_ecriture_incremente_la_version(api, contrat_id):
    version_initiale = version_de(api, contrat_id)

    api.contexte.contrats.annuler(contrat_id, "Changement de programme")

    assert version_de(api, contrat_id) == version_initiale + 1


def test_une_modification_concurrente_est_presentee_comme_un_conflit_a_rejouer(api, contrat_id, monkeypatch):
    # Côté API, l'erreur devient un 409 explicite, qui invite le client à recharger puis réessayer.
    def echoue(*_args, **_kwargs):
        raise ModificationConcurrente("version périmée")

    monkeypatch.setattr(ContratRepositorySql, "enregistrer", echoue)

    reponse = api.http.post(f"/api/v1/contrats/{contrat_id}/annulation")

    assert reponse.status_code == 409
    assert reponse.json()["code"] == "MODIFICATION_CONCURRENTE"
