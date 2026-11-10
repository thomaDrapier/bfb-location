# BFB – Gestion des locations automobiles

Back-end (API REST) de gestion des **clients**, des **véhicules** et des **contrats de location**,
réalisé pour le TP « nouveau BFB pour la gestion des locations automobiles ».

- **Java 21+ / Spring Boot 4**, base SQL (H2), schéma versionné (Flyway), API documentée (Swagger UI).
- **Architecture hexagonale** (ports et adaptateurs) : le métier est du Java pur, isolé de Spring, de la base et de HTTP.
- **188 tests automatisés** : règles métier, cas d'usage, API de bout en bout, concurrence, et règles d'architecture.

| Pour… | Lire |
|---|---|
| comprendre et justifier l'architecture | [docs/architecture.md](docs/architecture.md) |
| retrouver chaque règle du sujet, où elle est codée et testée | [docs/regles-metier.md](docs/regles-metier.md) |
| connaître les choix faits et les alternatives écartées | [docs/decisions.md](docs/decisions.md) |
| préparer la soutenance | [docs/Presentation-BFB-Location.pptx](docs/Presentation-BFB-Location.pptx) |

---

## 1. Démarrage rapide

**Prérequis : un JDK 21 ou plus récent** (`java -version`). Rien d'autre : Maven est téléchargé
automatiquement par le « wrapper » (`mvnw`) et la base de données est embarquée.

Sous Windows (PowerShell) :

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"
```

Sous Linux, macOS ou Git Bash :

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

Puis ouvrir **<http://localhost:8080/swagger-ui.html>** : toute l'API peut être essayée depuis le navigateur.

Le profil `demo` démarre avec une base en mémoire, **3 clients, 4 véhicules et 4 contrats d'exemple**,
et une **horloge réglable** pour simuler le temps qui passe. Sans ce profil, l'application démarre vide,
avec la vraie date, et conserve ses données dans le dossier `data/`.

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
        │   API REST            ┌────────── application ──────────┐   JPA     │
 HTTP ──┼─▶ (contrôleurs) ──▶ ports d'entrée                      │           │
        │                       │    cas d'usage ──▶ ports de sortie ──▶ base │
 nuit ──┼─▶ planificateur ──▶   │        │                        │   SQL     │
        │                       │        ▼                        │           │
        │                       │   ┌── domain ──┐                │  horloge  │
        │                       │   │ Client     │                │           │
        │                       │   │ Vehicule   │  règles métier │           │
        │                       │   │ Contrat    │  (Java pur)    │           │
        │                       │   └────────────┘                │           │
        │                       └─────────────────────────────────┘           │
        └─────────────────────────────────────────────────────────────────────┘
```

Les dépendances vont **toujours vers l'intérieur** : `infrastructure → application → domain`.
Le domaine et les cas d'usage ne contiennent aucun import Spring, JPA ou HTTP, et ce n'est pas une
simple convention : un test (`ArchitectureTest`) fait échouer le build si la règle est enfreinte.
Explications détaillées : [docs/architecture.md](docs/architecture.md).

## 6. Les tests

```powershell
.\mvnw.cmd verify
```

| Niveau | Ce qui est vérifié | Démarre Spring ? |
|---|---|---|
| Domaine (`domain/…Test`) | invariants, machine à états, chevauchement de périodes | non (millisecondes) |
| Cas d'usage (`application/service/…Test`) | les règles du sujet, avec de faux référentiels en mémoire et une horloge que l'on avance | non |
| Architecture (`ArchitectureTest`) | le sens des dépendances entre couches | non |
| API (`infrastructure/web/…ApiTest`) | les mêmes règles de bout en bout : HTTP → cas d'usage → JPA → base SQL | oui |
| Base (`ContraintesBaseDeDonneesTest`) | les contraintes d'unicité et d'intégrité posées en base | oui |
| Concurrence (`ReservationConcurrenteTest`) | huit réservations simultanées du même véhicule : une seule aboutit | oui |

## 7. Organisation du code

```
src/main/java/fr/bfb/location
├── domain                 le métier, en Java pur
│   ├── client             Client, Adresse, NumeroPermis
│   ├── vehicule           Vehicule, Immatriculation, EtatVehicule, Motorisation
│   ├── contrat            Contrat, Periode, EtatContrat, DisponibiliteVehicule
│   └── commun             erreurs métier, nettoyage des textes
├── application            les cas d'usage
│   ├── port/entree        ce que l'application offre (interfaces appelées par l'API)
│   ├── port/sortie        ce dont elle a besoin (référentiels, horloge)
│   └── service            l'orchestration des cas d'usage
└── infrastructure         la technique
    ├── web                API REST, format des erreurs
    ├── persistence        JPA : tables, requêtes, traduction domaine ↔ base
    ├── planification      passage quotidien du traitement « le temps qui passe »
    ├── horloge            vraie horloge / horloge réglable
    ├── config             assemblage des cas d'usage, transactions, Swagger
    └── demo               jeu de données et horloge de démonstration
src/main/resources/db/migration   schéma SQL versionné (Flyway)
```

## 8. Configuration

Tout se règle dans [`application.properties`](src/main/resources/application.properties) :

| Propriété | Défaut | Rôle |
|---|---|---|
| `spring.datasource.url` | `jdbc:h2:file:./data/bfb-location` | base de données |
| `bfb.fuseau-horaire` | `Europe/Paris` | fuseau utilisé pour savoir « quel jour on est » |
| `bfb.actualisation.cron` | `0 5 0 * * *` | heure du passage quotidien (00 h 05) |
| `bfb.actualisation.planifiee` | `true` | active ou non ce passage automatique |
| `bfb.horloge.reglable` | `false` | horloge réglable par l'API (profil `demo`) |
| `bfb.demo.jeu-de-donnees` | `false` | données d'exemple au démarrage (profil `demo`) |

## 9. Limites connues et évolutions possibles

Ce qui n'a volontairement pas été fait, et pourquoi, est détaillé dans [docs/decisions.md](docs/decisions.md). En résumé :

- **Pas d'authentification** : hors périmètre du sujet ; à ajouter (Spring Security, OAuth 2) avant toute mise en production.
- **Base H2** : idéale pour un TP (aucune installation). Passer à PostgreSQL revient à changer l'URL et le pilote ; le métier n'est pas touché.
- **Pas de pagination** des listes : sans objet à l'échelle du TP, nécessaire sur un vrai parc.
- **Pas de tarification** ni de facturation : le sujet n'en parle pas ; le modèle (`Periode`, `dateRetourEffective`) est prêt à les accueillir (pénalités de retard, par exemple).
- **Granularité à la journée** : pas d'heure de prise en charge ni de restitution.
