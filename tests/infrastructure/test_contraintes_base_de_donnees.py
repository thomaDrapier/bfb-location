"""Le dernier rempart : même si l'on contourne les cas d'usage et que l'on écrit directement dans
les tables, la base de données refuse les données qui violent les règles du sujet.

C'est ce qui protège l'application si deux demandes identiques arrivent au même instant et
passent toutes les deux le contrôle applicatif.
"""

import uuid
from datetime import date

import pytest

from bfb_location.infrastructure.erreurs_donnees import ConflitDeDonnees
from bfb_location.infrastructure.persistance.lignes import ClientLigne, ContratLigne, VehiculeLigne


@pytest.fixture
def inserer(api):
    """Insère des lignes dans une transaction à part entière, comme le ferait un cas d'usage."""
    def inserer(*lignes):
        with api.contexte.transactions.transaction() as session:
            session.add_all(lignes)
    return inserer


def client(nom: str, prenom: str, date_naissance: date, permis: str) -> ClientLigne:
    return ClientLigne(id=str(uuid.uuid4()), nom=nom, prenom=prenom, nom_normalise=nom, prenom_normalise=prenom,
                       date_naissance=date_naissance, numero_permis=permis, adresse_rue="1 rue du Test",
                       adresse_code_postal="75001", adresse_ville="Paris", adresse_pays="France")


def vehicule(immatriculation: str) -> VehiculeLigne:
    return VehiculeLigne(id=str(uuid.uuid4()), marque="Renault", modele="Clio", motorisation="ESSENCE",
                         couleur="Bleu", immatriculation=immatriculation, date_acquisition=date(2023, 6, 15),
                         etat="DISPONIBLE")


def contrat(client_id: str, vehicule_id: str, debut: date, fin: date, etat: str = "EN_ATTENTE") -> ContratLigne:
    return ContratLigne(id=str(uuid.uuid4()), client_id=client_id, vehicule_id=vehicule_id, date_debut=debut,
                        date_fin=fin, etat=etat)


def test_la_base_refuse_deux_clients_de_meme_identite(inserer):
    inserer(client("dupont", "marie", date(1990, 4, 12), "PERMIS001"))

    with pytest.raises(ConflitDeDonnees):
        inserer(client("dupont", "marie", date(1990, 4, 12), "PERMIS002"))


def test_la_base_refuse_deux_clients_avec_le_meme_numero_de_permis(inserer):
    inserer(client("dupont", "marie", date(1990, 4, 12), "PERMIS001"))

    with pytest.raises(ConflitDeDonnees):
        inserer(client("benali", "karim", date(1985, 11, 3), "PERMIS001"))


def test_la_base_refuse_deux_vehicules_de_meme_immatriculation(inserer):
    inserer(vehicule("AB-123-CD"))

    with pytest.raises(ConflitDeDonnees):
        inserer(vehicule("AB-123-CD"))


def test_la_base_refuse_un_contrat_sans_client_ni_vehicule_existants(inserer):
    with pytest.raises(ConflitDeDonnees):
        inserer(contrat(str(uuid.uuid4()), str(uuid.uuid4()), date(2026, 12, 1), date(2026, 12, 5)))


def test_la_base_refuse_un_contrat_dont_la_fin_precede_le_debut(inserer):
    marie = client("dupont", "marie", date(1990, 4, 12), "PERMIS001")
    clio = vehicule("AB-123-CD")
    inserer(marie, clio)

    with pytest.raises(ConflitDeDonnees):
        inserer(contrat(marie.id, clio.id, date(2026, 12, 5), date(2026, 12, 1)))


def test_la_base_refuse_un_etat_inconnu(inserer):
    marie = client("dupont", "marie", date(1990, 4, 12), "PERMIS001")
    clio = vehicule("AB-123-CD")
    inserer(marie, clio)

    with pytest.raises(ConflitDeDonnees):
        inserer(contrat(marie.id, clio.id, date(2026, 12, 1), date(2026, 12, 5), etat="VOLE"))
