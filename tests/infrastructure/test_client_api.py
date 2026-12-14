from .conftest import json_client, json_contrat, jour


def test_creer_un_client_renvoie_201_avec_son_adresse_dans_l_en_tete_location(api):
    reponse = api.http.post("/api/v1/clients", json=json_client("Dupont", "Marie", "1990-04-12", "12 ab 34567"))

    assert reponse.status_code == 201
    corps = reponse.json()
    assert reponse.headers["Location"] == f"/api/v1/clients/{corps['id']}"
    assert corps["nom"] == "Dupont"
    assert corps["dateNaissance"] == "1990-04-12"
    # Le numéro de permis est renvoyé sous sa forme canonique.
    assert corps["numeroPermis"] == "12AB34567"
    # Le pays n'était pas fourni : valeur par défaut.
    assert corps["adresse"]["pays"] == "France"


def test_un_doublon_d_identite_est_refuse_en_409_meme_avec_une_autre_casse(api):
    api.creer_client("Dupont", "Marie", "1990-04-12", "12AB34567")

    reponse = api.http.post("/api/v1/clients", json=json_client("DUPONT", "marie", "1990-04-12", "99ZZ99999"))

    assert reponse.status_code == 409
    assert reponse.json()["code"] == "CLIENT_DEJA_EXISTANT"
    assert reponse.json()["status"] == 409
    assert reponse.headers["content-type"] == "application/problem+json"


def test_un_numero_de_permis_deja_attribue_est_refuse_en_409(api):
    api.creer_client("Dupont", "Marie", "1990-04-12", "12AB34567")

    reponse = api.http.post("/api/v1/clients", json=json_client("Durand", "Paul", "1980-01-01", "12-AB-34567"))

    assert reponse.status_code == 409
    assert reponse.json()["code"] == "PERMIS_DEJA_ATTRIBUE"


def test_une_saisie_incomplete_renvoie_400_avec_la_liste_des_champs_en_erreur(api):
    reponse = api.http.post("/api/v1/clients", json={
        "nom": "", "prenom": "Marie", "numeroPermis": "12AB34567",
        "adresse": {"rue": "12 rue de la Paix", "codePostal": "75002"},
    })

    assert reponse.status_code == 400
    corps = reponse.json()
    assert corps["code"] == "REQUETE_INVALIDE"
    assert sorted(c["champ"] for c in corps["champs"]) == ["adresse.ville", "dateNaissance", "nom"]
    assert all(c["message"] for c in corps["champs"])


def test_un_client_mineur_est_refuse_en_400(api):
    reponse = api.http.post("/api/v1/clients", json=json_client("Petit", "Léo", "2010-01-01", "12AB34567"))

    assert reponse.status_code == 400
    assert reponse.json()["code"] == "CLIENT_MINEUR"


def test_un_json_illisible_renvoie_400(api):
    reponse = api.http.post("/api/v1/clients", json={"nom": "Dupont", "dateNaissance": "12/04/1990"})
    assert reponse.status_code == 400
    assert reponse.json()["code"] == "REQUETE_ILLISIBLE"

    reponse = api.http.post("/api/v1/clients", content=b"{ pas du json", headers={"Content-Type": "application/json"})
    assert reponse.status_code == 400
    assert reponse.json()["code"] == "REQUETE_ILLISIBLE"


def test_un_client_inconnu_renvoie_404_et_un_identifiant_mal_forme_400(api):
    reponse = api.http.get("/api/v1/clients/00000000-0000-0000-0000-000000000000")
    assert reponse.status_code == 404
    assert reponse.json()["code"] == "CLIENT_INTROUVABLE"

    reponse = api.http.get("/api/v1/clients/pas-un-uuid")
    assert reponse.status_code == 400
    assert reponse.json()["code"] == "PARAMETRE_INVALIDE"


def test_un_client_peut_etre_consulte_liste_modifie_puis_supprime(api):
    id = api.creer_client("Dupont", "Marie", "1990-04-12", "12AB34567")
    api.creer_client("Benali", "Karim", "1985-11-03", "98ZX76543")

    reponse = api.http.get(f"/api/v1/clients/{id}")
    assert reponse.status_code == 200
    assert reponse.json()["prenom"] == "Marie"

    # La liste est triée par nom.
    reponse = api.http.get("/api/v1/clients")
    assert reponse.status_code == 200
    assert [c["nom"] for c in reponse.json()] == ["Benali", "Dupont"]

    reponse = api.http.put(f"/api/v1/clients/{id}", json=json_client("Dupont-Martin", "Marie", "1990-04-12",
                                                                      "12AB34567"))
    assert reponse.status_code == 200
    assert reponse.json()["id"] == id
    assert reponse.json()["nom"] == "Dupont-Martin"

    assert api.http.delete(f"/api/v1/clients/{id}").status_code == 204
    assert api.http.get(f"/api/v1/clients/{id}").status_code == 404


def test_modifier_un_client_ne_doit_pas_creer_de_doublon(api):
    api.creer_client("Dupont", "Marie", "1990-04-12", "12AB34567")
    id_karim = api.creer_client("Benali", "Karim", "1985-11-03", "98ZX76543")

    reponse = api.http.put(f"/api/v1/clients/{id_karim}", json=json_client("Dupont", "Marie", "1990-04-12",
                                                                            "98ZX76543"))

    assert reponse.status_code == 409
    assert reponse.json()["code"] == "CLIENT_DEJA_EXISTANT"


def test_un_client_qui_a_un_contrat_ne_peut_pas_etre_supprime(api):
    client = api.creer_client("Dupont", "Marie", "1990-04-12", "12AB34567")
    vehicule = api.creer_vehicule("Renault", "Clio", "AB-123-CD")
    api.creer_contrat(client, vehicule, 5, 8)

    reponse = api.http.delete(f"/api/v1/clients/{client}")

    assert reponse.status_code == 422
    assert reponse.json()["code"] == "CLIENT_AVEC_CONTRATS"
    assert reponse.json()["instance"].endswith(client)


def test_une_adresse_inconnue_et_une_methode_non_prevue_ont_aussi_leur_code(api):
    reponse = api.http.get("/api/v1/inexistant")
    assert reponse.status_code == 404
    assert reponse.json()["code"] == "ADRESSE_INCONNUE"

    reponse = api.http.patch("/api/v1/clients", json=json_contrat("a", "b", jour(1), jour(2)))
    assert reponse.status_code == 405
    assert reponse.json()["code"] == "METHODE_NON_AUTORISEE"
