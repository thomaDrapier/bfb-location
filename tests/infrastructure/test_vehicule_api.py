from .conftest import json_vehicule, jour


def test_un_vehicule_cree_est_disponible_et_sa_plaque_est_normalisee(api):
    reponse = api.http.post("/api/v1/vehicules", json=json_vehicule("Renault", "Clio", "ab 123 cd"))

    assert reponse.status_code == 201
    corps = reponse.json()
    assert corps["immatriculation"] == "AB-123-CD"
    assert corps["motorisation"] == "ESSENCE"
    assert corps["etat"] == "DISPONIBLE"


def test_une_immatriculation_deja_utilisee_est_refusee_en_409(api):
    api.creer_vehicule("Renault", "Clio", "AB-123-CD")

    reponse = api.http.post("/api/v1/vehicules", json=json_vehicule("Peugeot", "308", "ab123cd"))

    assert reponse.status_code == 409
    assert reponse.json()["code"] == "IMMATRICULATION_DEJA_UTILISEE"


def test_une_motorisation_inconnue_renvoie_400(api):
    reponse = api.http.post("/api/v1/vehicules", json=json_vehicule("Renault", "Clio", "AB-123-CD", "VAPEUR"))

    assert reponse.status_code == 400
    assert reponse.json()["code"] == "REQUETE_ILLISIBLE"


def test_la_fiche_se_modifie_mais_pas_l_etat(api):
    id = api.creer_vehicule("Renault", "Clio", "AB-123-CD")

    reponse = api.http.put(f"/api/v1/vehicules/{id}", json=json_vehicule("Renault", "Clio V", "AB-123-CD"))

    assert reponse.status_code == 200
    assert reponse.json()["modele"] == "Clio V"
    assert reponse.json()["etat"] == "DISPONIBLE"


def test_panne_puis_remise_en_service(api):
    id = api.creer_vehicule("Renault", "Clio", "AB-123-CD")

    reponse = api.http.post(f"/api/v1/vehicules/{id}/panne")
    assert reponse.status_code == 200
    assert reponse.json()["vehicule"]["etat"] == "EN_PANNE"
    assert reponse.json()["contratsAnnules"] == []

    # Déclarer deux fois la même panne n'a pas de sens.
    reponse = api.http.post(f"/api/v1/vehicules/{id}/panne")
    assert reponse.status_code == 422
    assert reponse.json()["code"] == "VEHICULE_DEJA_EN_PANNE"

    assert len(api.http.get("/api/v1/vehicules", params={"etat": "EN_PANNE"}).json()) == 1

    reponse = api.http.post(f"/api/v1/vehicules/{id}/remise-en-service")
    assert reponse.status_code == 200
    assert reponse.json()["etat"] == "DISPONIBLE"


def test_la_liste_des_vehicules_louables_tient_compte_des_contrats_et_des_pannes(api):
    client = api.creer_client("Dupont", "Marie", "1990-04-12", "12AB34567")
    clio = api.creer_vehicule("Renault", "Clio", "AB-123-CD")
    peugeot = api.creer_vehicule("Peugeot", "308", "EF-456-GH")
    api.creer_vehicule("Toyota", "Yaris", "MN-012-OP")
    api.creer_contrat(client, clio, 5, 8)
    assert api.http.post(f"/api/v1/vehicules/{peugeot}/panne").status_code == 200

    reponse = api.http.get("/api/v1/vehicules/disponibles", params={"dateDebut": jour(7), "dateFin": jour(10)})
    assert reponse.status_code == 200
    assert [v["immatriculation"] for v in reponse.json()] == ["MN-012-OP"]

    reponse = api.http.get("/api/v1/vehicules/disponibles", params={"dateDebut": jour(9), "dateFin": jour(12)})
    assert len(reponse.json()) == 2


def test_les_parametres_de_recherche_sont_controles(api):
    reponse = api.http.get("/api/v1/vehicules/disponibles", params={"dateDebut": jour(7)})
    assert reponse.status_code == 400
    assert reponse.json()["code"] == "PARAMETRE_MANQUANT"

    reponse = api.http.get("/api/v1/vehicules/disponibles", params={"dateDebut": jour(7), "dateFin": jour(3)})
    assert reponse.status_code == 400
    assert reponse.json()["code"] == "PERIODE_INVALIDE"

    reponse = api.http.get("/api/v1/vehicules", params={"etat": "VOLE"})
    assert reponse.status_code == 400
    assert reponse.json()["code"] == "PARAMETRE_INVALIDE"


def test_un_vehicule_sans_contrat_peut_etre_retire_du_parc(api):
    id = api.creer_vehicule("Renault", "Clio", "AB-123-CD")

    assert api.http.delete(f"/api/v1/vehicules/{id}").status_code == 204
    reponse = api.http.get(f"/api/v1/vehicules/{id}")
    assert reponse.status_code == 404
    assert reponse.json()["code"] == "VEHICULE_INTROUVABLE"
