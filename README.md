# BFB – Gestion des locations automobiles

Back-end (API REST) de gestion des **clients**, des **véhicules** et des **contrats de location**,
réalisé pour le TP « nouveau BFB pour la gestion des locations automobiles ».

- **Python 3.11+ / FastAPI**, base SQL (SQLite via SQLAlchemy), schéma versionné (migrations SQL), API documentée (Swagger UI).
- **Architecture hexagonale** (ports et adaptateurs) : le métier est du Python pur, isolé de FastAPI, de la base et de HTTP.
- **209 tests automatisés** (pytest) : règles métier, cas d'usage, API de bout en bout, concurrence, et règles d'architecture.

| Pour… | Lire |
|---|---|
| comprendre et justifier l'architecture | [docs/architecture.md](docs/architecture.md) |
| retrouver chaque règle du sujet, où elle est codée et testée | [docs/regles-metier.md](docs/regles-metier.md) |
| connaître les choix faits et les alternatives écartées | [docs/decisions.md](docs/decisions.md) |
| préparer la soutenance | [docs/Presentation-BFB-Location.pptx](docs/Presentation-BFB-Location.pptx) |

---

## 1. Démarrage rapide

**Prérequis : Python 3.11 ou plus récent** (`python --version`). La base de données (SQLite) est
fournie avec Python : rien d'autre à installer.

Sous Windows (PowerShell) :

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -e ".[dev]"
python -m bfb_location --profil demo
```

Sous Linux, macOS ou Git Bash :

```bash
python3 -m venv .venv
source .venv/bin/activate
pip install -e ".[dev]"
python -m bfb_location --profil demo
```

Puis ouvrir **<http://localhost:8080/docs>** : toute l'API peut être essayée depuis le navigateur.

Le profil `demo` démarre avec une base jetable, **3 clients, 4 véhicules et 4 contrats d'exemple**,
et une **horloge réglable** pour simuler le temps qui passe. Sans ce profil (`python -m bfb_location`),
l'application démarre vide, avec la vraie date, et conserve ses données dans le dossier `data/`.

Options utiles : `--port 9000`, `--hote 0.0.0.0` (accepter les connexions d'autres machines).
L'état de santé est publié sur <http://localhost:8080/health>.

## 2. Démonstration en 2 minutes

Application démarrée avec le profil `demo`, dans un second terminal :

```powershell
.\demo\scenario-demo.ps1
```

Le script rejoue une à une les règles du sujet (doublons refusés, véhicule déjà loué, panne qui annule
les contrats en attente, retard, annulation du contrat suivant, restitution) et affiche les réponses de l'API.
Ajouter `-SansPause` pour tout enchaîner. Redémarrer l'application avant de le rejouer.

Le « voyage dans le temps » se fait aussi à la main :

```bash
curl -X PUT http://localhost:8080/api/v1/demo/horloge \
     -H "Content-Type: application/json" -d '{"date": "2026-12-20"}'
```

La réponse liste les contrats démarrés, passés en retard et annulés par ce changement de date.

## 3. L'API en un coup d'œil

Toutes les adresses commencent par `/api/v1`.

| Méthode | Adresse | Rôle |
|---|---|---|
| `POST` `GET` | `/clients` | créer, lister les clients |
| `GET` `PUT` `DELETE` | `/clients/{id}` | consulter, modifier, supprimer un client |
| `POST` `GET` | `/vehicules` | ajouter un véhicule, lister (filtre `?etat=`) |
| `GET` `PUT` `DELETE` | `/vehicules/{id}` | consulter, modifier, retirer un véhicule |
| `GET` | `/vehicules/disponibles?dateDebut=&dateFin=` | véhicules louables sur une période |
| `POST` | `/vehicules/{id}/panne` | déclarer une panne (annule les contrats en attente) |
| `POST` | `/vehicules/{id}/remise-en-service` | le véhicule réparé redevient disponible |
| `POST` `GET` | `/contrats` | créer un contrat, rechercher (filtres `?etat=&clientId=&vehiculeId=`) |
| `GET` | `/contrats/{id}` | consulter un contrat |
| `POST` | `/contrats/{id}/annulation` | annuler un contrat en attente |
| `POST` | `/contrats/{id}/restitution` | le client rend le véhicule |
| `POST` | `/contrats/actualisation` | appliquer « le temps qui passe » (fait aussi chaque nuit) |
| `GET` `PUT` `DELETE` | `/demo/horloge` | régler la date du jour (profil `demo` uniquement) |

Les erreurs suivent le format standard *Problem Details* (RFC 9457) et portent un `code` stable :

```json
{
  "title": "Conflit",
  "status": 409,
  "detail": "Le véhicule AB-123-CD est déjà réservé du 2026-12-10 au 2026-12-15 (contrat …, état EN_ATTENTE).",
  "instance": "/api/v1/contrats",
  "code": "VEHICULE_DEJA_LOUE"
}
```

| Code HTTP | Signification | Exemples de `code` |
|---|---|---|
| 400 | donnée invalide | `REQUETE_INVALIDE`, `PERIODE_INVALIDE`, `CLIENT_MINEUR`, `CONTRAT_DANS_LE_PASSE` |
| 404 | ressource introuvable | `CLIENT_INTROUVABLE`, `VEHICULE_INTROUVABLE`, `CONTRAT_INTROUVABLE` |
| 409 | conflit avec l'existant | `CLIENT_DEJA_EXISTANT`, `PERMIS_DEJA_ATTRIBUE`, `IMMATRICULATION_DEJA_UTILISEE`, `VEHICULE_DEJA_LOUE` |
| 422 | règle métier non respectée | `VEHICULE_EN_PANNE`, `TRANSITION_CONTRAT_INTERDITE`, `CLIENT_AVEC_CONTRATS` |

## 4. Les règles métier

Les sept règles du sujet sont toutes codées **dans le domaine** et couvertes par des tests :

1. un client est unique par son nom, son prénom et sa date de naissance ;
2. deux clients ne peuvent pas avoir le même numéro de permis ;
3. un véhicule est unique par son immatriculation ;
4. un client peut louer plusieurs véhicules sur la même période, mais un véhicule n'est loué que par un seul client à la fois ;
5. un véhicule en panne ne peut pas être loué ;
6. déclarer un véhicule en panne annule automatiquement ses contrats en attente ;
7. un véhicule non rendu à la date de fin fait passer le contrat « en retard » ; si ce retard empêche le contrat suivant de démarrer, celui-ci est annulé.

Le sujet invitait à en proposer d'autres : dix règles complémentaires ont été ajoutées (client majeur,
pas de contrat dans le passé, panne en cours de location, etc.). Le détail, avec pour chaque règle
l'endroit où elle est codée et les tests qui la vérifient, est dans [docs/regles-metier.md](docs/regles-metier.md).

États d'un contrat :

```
              ┌──────────▶ ANNULE
              │
EN_ATTENTE ───┴──▶ EN_COURS ──────────────▶ TERMINE
                       │                       ▲
                       └──▶ EN_RETARD ─────────┘
```

## 5. L'architecture en une image

```
        ┌────────────────────────── infrastructure ──────────────────────────┐
        │                                                                     │
        │   API REST            ┌────────── application ──────────┐ SQLAlchemy│
 HTTP ──┼─▶ (routes)  ──────▶ ports d'entrée                      │           │
        │                       │    cas d'usage ──▶ ports de sortie ──▶ base │
 nuit ──┼─▶ planificateur ──▶   │        │                        │   SQL     │
        │                       │        ▼                        │           │
        │                       │   ┌── domain ──┐                │  horloge  │
        │                       │   │ Client     │                │           │
        │                       │   │ Vehicule   │  règles métier │           │
        │                       │   │ Contrat    │ (Python pur)   │           │
        │                       │   └────────────┘                │           │
        │                       └─────────────────────────────────┘           │
        └─────────────────────────────────────────────────────────────────────┘
```

Les dépendances vont **toujours vers l'intérieur** : `infrastructure → application → domain`.
Le domaine et les cas d'usage n'importent ni FastAPI, ni SQLAlchemy, ni rien qui touche à HTTP, et ce
n'est pas une simple convention : un test (`tests/test_architecture.py`) échoue si la règle est enfreinte.
Explications détaillées : [docs/architecture.md](docs/architecture.md).

## 6. Les tests

```bash
pytest
```

| Niveau | Ce qui est vérifié | Démarre l'application ? |
|---|---|---|
| Domaine (`tests/domain`) | invariants, machine à états, chevauchement de périodes | non (millisecondes) |
| Cas d'usage (`tests/application`) | les règles du sujet, avec de faux référentiels en mémoire et une horloge que l'on avance | non |
| Architecture (`tests/test_architecture.py`) | le sens des dépendances entre couches | non |
| API (`tests/infrastructure/test_*_api.py`) | les mêmes règles de bout en bout : HTTP → cas d'usage → SQLAlchemy → base SQL | oui |
| Base (`test_contraintes_base_de_donnees.py`, `test_verrou_optimiste.py`) | les contraintes d'unicité et d'intégrité posées en base, le verrou optimiste | oui |
| Concurrence (`test_reservation_concurrente.py`) | huit réservations simultanées du même véhicule : une seule aboutit | oui |

## 7. Organisation du code

```
src/bfb_location
├── domain                 le métier, en Python pur
│   ├── client.py          Client, Adresse, NumeroPermis
│   ├── vehicule.py        Vehicule, Immatriculation, EtatVehicule, Motorisation
│   ├── contrat.py         Contrat, Periode, EtatContrat, FiltreContrats
│   ├── disponibilite.py   « ce véhicule peut-il être loué sur cette période ? »
│   └── commun.py          erreurs métier, nettoyage des textes
├── application            les cas d'usage
│   ├── ports/entree.py    ce que l'application offre (interfaces appelées par l'API)
│   ├── ports/sortie.py    ce dont elle a besoin (référentiels, horloge)
│   └── services           l'orchestration des cas d'usage
├── infrastructure         la technique
│   ├── web                API REST (FastAPI), format des échanges et des erreurs
│   ├── persistance        SQLAlchemy : tables, requêtes, transactions, migrations
│   │   └── scripts        schéma SQL versionné (V1__…sql)
│   ├── planification.py   passage quotidien du traitement « le temps qui passe »
│   ├── horloge.py         vraie horloge / horloge réglable
│   ├── config             paramètres, assemblage des cas d'usage et des transactions, application
│   └── demo               jeu de données et horloge de démonstration
└── __main__.py            lanceur : python -m bfb_location
tests                      mêmes niveaux que le code : domain, application, infrastructure
```

## 8. Configuration

Deux profils : `defaut` et `demo` (`--profil demo`, ou variable `BFB_PROFIL=demo`).
Chaque réglage peut ensuite être modifié par une variable d'environnement
(voir [`parametres.py`](src/bfb_location/infrastructure/config/parametres.py)) :

| Variable | Défaut | Rôle |
|---|---|---|
| `BFB_BASE_DE_DONNEES` | `sqlite:///data/bfb-location.db` | base de données (URL SQLAlchemy) ; vide = base jetable |
| `BFB_FUSEAU_HORAIRE` | `Europe/Paris` | fuseau utilisé pour savoir « quel jour on est » |
| `BFB_ACTUALISATION_HEURE` | `00:05` | heure du passage quotidien |
| `BFB_ACTUALISATION_PLANIFIEE` | `true` | active ou non ce passage automatique |
| `BFB_HORLOGE_REGLABLE` | `false` (`true` en `demo`) | horloge réglable par l'API |
| `BFB_DEMO_JEU_DE_DONNEES` | `false` (`true` en `demo`) | données d'exemple au démarrage |

Pour examiner la base locale : `sqlite3 data/bfb-location.db` (ou tout outil compatible SQLite).

## 9. Limites connues et évolutions possibles

Ce qui n'a volontairement pas été fait, et pourquoi, est détaillé dans [docs/decisions.md](docs/decisions.md). En résumé :

- **Pas d'authentification** : hors périmètre du sujet ; à ajouter (OAuth 2 / OpenID Connect, par exemple via les dépendances de sécurité de FastAPI) avant toute mise en production.
- **Base SQLite** : idéale pour un TP (aucune installation). Passer à PostgreSQL revient à changer l'URL (`BFB_BASE_DE_DONNEES`) et à installer le pilote ; le métier n'est pas touché.
- **Pas de pagination** des listes : sans objet à l'échelle du TP, nécessaire sur un vrai parc.
- **Pas de tarification** ni de facturation : le sujet n'en parle pas ; le modèle (`Periode`, `dateRetourEffective`) est prêt à les accueillir (pénalités de retard, par exemple).
- **Granularité à la journée** : pas d'heure de prise en charge ni de restitution.
