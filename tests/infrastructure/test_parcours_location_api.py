"""Les règles métier du sujet, rejouées de bout en bout à travers l'API REST et la vraie base.
Chaque test correspond à une phrase du cahier des charges."""

from types import SimpleNamespace

import pytest

from .conftest import JOUR_J, json_contrat, jour


@pytest.fixture
def p(api):
    """Le parc et les clients de départ."""
    return SimpleNamespace(
        marie=api.creer_client("Dupont", "Marie", "1990-04-12", "12AB34567"),
        karim=api.creer_client("Benali", "Karim", "1985-11-03", "98ZX76543"),
        clio=api.creer_vehicule("Renault", "Clio", "AB-123-CD"),
        peugeot=api.creer_vehicule("Peugeot", "308", "EF-456-GH"),
    )


def etat(api, ressource: str, id: str) -> str:
    return api.http.get(f"/api/v1/{ressource}/{id}").json()["etat"]


def test_un_contrat_lie_un_client_et_un_vehicule(api, p):
    reponse = api.http.post("/api/v1/contrats", json=json_contrat(p.marie, p.clio, jour(5), jour(8)))

    assert reponse.status_code == 201
    corps = reponse.json()
    assert corps["id"]
    assert corps["clientId"] == p.marie
    assert corps["vehiculeId"] == p.clio
    assert corps["dateDebut"] == jour(5)
    assert corps["dateFin"] == jour(8)
    assert corps["etat"] == "EN_ATTENTE"
    # Les champs vides ne sont pas écrits dans le JSON.
    assert "motifCloture" not in corps
    assert "dateRetourEffective" not in corps


def test_un_vehicule_ne_peut_etre_loue_que_par_un_seul_client_sur_une_periode_donnee(api, p):
    api.creer_contrat(p.marie, p.clio, 5, 8)

    reponse = api.http.post("/api/v1/contrats", json=json_contrat(p.karim, p.clio, jour(8), jour(10)))
    assert reponse.status_code == 409
    assert reponse.json()["code"] == "VEHICULE_DEJA_LOUE"

    # Dès le lendemain de la fin du premier contrat, le véhicule est de nouveau réservable.
    reponse = api.http.post("/api/v1/contrats", json=json_contrat(p.karim, p.clio, jour(9), jour(10)))
    assert reponse.status_code == 201


def test_un_client_peut_louer_plusieurs_vehicules_sur_la_meme_periode(api, p):
    api.creer_contrat(p.marie, p.clio, 5, 8)

    reponse = api.http.post("/api/v1/contrats", json=json_contrat(p.marie, p.peugeot, jour(5), jour(8)))
    assert reponse.status_code == 201

    assert len(api.http.get("/api/v1/contrats", params={"clientId": p.marie}).json()) == 2


def test_un_vehicule_en_panne_ne_peut_pas_etre_loue(api, p):
    assert api.http.post(f"/api/v1/vehicules/{p.clio}/panne").status_code == 200

    reponse = api.http.post("/api/v1/contrats", json=json_contrat(p.marie, p.clio, jour(5), jour(8)))

    assert reponse.status_code == 422
    assert reponse.json()["code"] == "VEHICULE_EN_PANNE"


def test_declarer_une_panne_annule_automatiquement_les_contrats_en_attente(api, p):
    premier = api.creer_contrat(p.marie, p.clio, 5, 8)
    second = api.creer_contrat(p.karim, p.clio, 10, 12)
    sur_la_peugeot = api.creer_contrat(p.marie, p.peugeot, 5, 8)

    reponse = api.http.post(f"/api/v1/vehicules/{p.clio}/panne")

    assert reponse.status_code == 200
    assert reponse.json()["vehicule"]["etat"] == "EN_PANNE"
    assert len(reponse.json()["contratsAnnules"]) == 2
    assert reponse.json()["contratsInterrompus"] == []

    assert etat(api, "contrats", premier) == "ANNULE"
    contrat = api.http.get(f"/api/v1/contrats/{second}").json()
    assert contrat["etat"] == "ANNULE"
    assert contrat["motifCloture"]
    # Le contrat de l'autre véhicule n'est pas concerné.
    assert etat(api, "contrats", sur_la_peugeot) == "EN_ATTENTE"


def test_un_vehicule_non_ramene_fait_passer_le_contrat_en_retard_puis_annule_le_contrat_suivant(api, p):
    # Marie prend la Clio aujourd'hui pour 4 jours (J à J+3) ; Karim l'a réservée de J+6 à J+9.
    de_marie = api.creer_contrat(p.marie, p.clio, 0, 3)
    de_karim = api.creer_contrat(p.karim, p.clio, 6, 9)
    assert etat(api, "contrats", de_marie) == "EN_COURS"
    assert etat(api, "vehicules", p.clio) == "EN_LOCATION"

    # J+3 : dernier jour prévu, rien à signaler.
    rapport = api.aller_au_jour(3)
    assert rapport["contratsPassesEnRetard"] == []
    assert rapport["contratsAnnules"] == []

    # J+4 : Marie n'a pas rendu la Clio -> son contrat passe EN_RETARD.
    rapport = api.aller_au_jour(4)
    assert rapport["date"] == jour(4)
    assert [c["id"] for c in rapport["contratsPassesEnRetard"]] == [de_marie]
    assert etat(api, "contrats", de_karim) == "EN_ATTENTE"

    # J+6 : le retard s'éternise et empêche le contrat de Karim de démarrer -> ANNULE.
    rapport = api.aller_au_jour(6)
    assert [c["id"] for c in rapport["contratsAnnules"]] == [de_karim]
    assert len(api.http.get("/api/v1/contrats", params={"etat": "EN_RETARD"}).json()) == 1

    # J+7 : Marie rend enfin la Clio -> contrat TERMINE, véhicule de nouveau DISPONIBLE.
    api.aller_au_jour(7)
    reponse = api.http.post(f"/api/v1/contrats/{de_marie}/restitution")
    assert reponse.status_code == 200
    assert reponse.json()["etat"] == "TERMINE"
    assert reponse.json()["dateRetourEffective"] == jour(7)
    assert etat(api, "vehicules", p.clio) == "DISPONIBLE"


def test_un_contrat_en_attente_demarre_tout_seul_le_jour_venu(api, p):
    contrat = api.creer_contrat(p.marie, p.clio, 5, 8)

    rapport = api.aller_au_jour(5)

    assert [c["id"] for c in rapport["contratsDemarres"]] == [contrat]
    assert etat(api, "contrats", contrat) == "EN_COURS"
    assert etat(api, "vehicules", p.clio) == "EN_LOCATION"


def test_le_traitement_du_temps_qui_passe_peut_etre_declenche_a_la_demande_et_rejoue_sans_effet(api, p):
    from datetime import timedelta

    api.creer_contrat(p.marie, p.clio, 0, 3)
    api.horloge.regler_sur(JOUR_J + timedelta(days=4))

    reponse = api.http.post("/api/v1/contrats/actualisation")
    assert reponse.status_code == 200
    assert len(reponse.json()["contratsPassesEnRetard"]) == 1

    reponse = api.http.post("/api/v1/contrats/actualisation")
    assert reponse.status_code == 200
    assert reponse.json()["contratsPassesEnRetard"] == []


def test_un_contrat_en_attente_peut_etre_annule_mais_pas_un_contrat_en_cours(api, p):
    en_attente = api.creer_contrat(p.marie, p.clio, 5, 8)
    en_cours = api.creer_contrat(p.karim, p.peugeot, 0, 3)

    reponse = api.http.post(f"/api/v1/contrats/{en_attente}/annulation", json={"motif": "Changement de dates"})
    assert reponse.status_code == 200
    assert reponse.json()["etat"] == "ANNULE"
    assert reponse.json()["motifCloture"] == "Changement de dates"

    # Le corps de la requête est facultatif ; mais un contrat en cours ne s'annule pas.
    reponse = api.http.post(f"/api/v1/contrats/{en_cours}/annulation")
    assert reponse.status_code == 422
    assert reponse.json()["code"] == "TRANSITION_CONTRAT_INTERDITE"


def test_les_demandes_incoherentes_sont_refusees(api, p):
    # Dates inversées.
    reponse = api.http.post("/api/v1/contrats", json=json_contrat(p.marie, p.clio, jour(8), jour(5)))
    assert (reponse.status_code, reponse.json()["code"]) == (400, "PERIODE_INVALIDE")
    # Début dans le passé.
    reponse = api.http.post("/api/v1/contrats", json=json_contrat(p.marie, p.clio, jour(-1), jour(5)))
    assert (reponse.status_code, reponse.json()["code"]) == (400, "CONTRAT_DANS_LE_PASSE")
    # Client inexistant.
    reponse = api.http.post("/api/v1/contrats", json=json_contrat("00000000-0000-0000-0000-000000000000", p.clio,
                                                                   jour(5), jour(8)))
    assert (reponse.status_code, reponse.json()["code"]) == (404, "CLIENT_INTROUVABLE")
    # Champs manquants.
    reponse = api.http.post("/api/v1/contrats", json={"clientId": p.marie})
    assert reponse.status_code == 400
    assert len(reponse.json()["champs"]) == 3
    # Restitution d'un véhicule qui n'est pas parti.
    en_attente = api.creer_contrat(p.marie, p.clio, 5, 8)
    reponse = api.http.post(f"/api/v1/contrats/{en_attente}/restitution")
    assert (reponse.status_code, reponse.json()["code"]) == (422, "TRANSITION_CONTRAT_INTERDITE")
