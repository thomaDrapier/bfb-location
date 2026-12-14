# Architecture

Le sujet demande « un soin particulier à l'architecture » et de savoir « présenter et justifier [les] choix ».
Ce document explique l'architecture retenue, **pourquoi** elle a été choisie, et comment elle est garantie.

## 1. Le choix : une architecture hexagonale

Aussi appelée « ports et adaptateurs ». L'idée tient en une phrase :

> **Le métier est au centre et ne dépend de rien. La technique est autour et dépend du métier.**

```mermaid
flowchart LR
    subgraph ENTREE["Adaptateurs d'entrée"]
        REST["API REST<br/>(routes FastAPI)"]
        PLAN["Planificateur<br/>(chaque nuit)"]
    end

    subgraph HEXA["L'hexagone : aucun framework"]
        direction TB
        PE(["Ports d'entrée<br/>ClientUseCases, VehiculeUseCases,<br/>ContratUseCases, ActualisationContratsUseCase"])
        APP["Cas d'usage<br/>(services applicatifs)"]
        DOM["Domaine<br/>Client · Vehicule · Contrat<br/>règles métier"]
        PS(["Ports de sortie<br/>ClientRepository, VehiculeRepository,<br/>ContratRepository, Horloge"])
        PE --> APP --> DOM
        APP --> PS
    end

    subgraph SORTIE["Adaptateurs de sortie"]
        SQL["Persistance SQLAlchemy"]
        HOR["Horloge système<br/>ou réglable"]
    end

    REST --> PE
    PLAN --> PE
    PS -.réalisé par.-> SQL
    PS -.réalisé par.-> HOR
    SQL --> BDD[("Base SQL")]
```

Trois couches, trois paquets Python :

| Couche | Paquet | Contenu | Dépend de |
|---|---|---|---|
| **Domaine** | `bfb_location.domain` | les objets métier et leurs règles : `Client`, `Vehicule`, `Contrat`, `Periode`… | rien (Python pur, bibliothèque standard) |
| **Application** | `bfb_location.application` | les cas d'usage, et les **ports** (interfaces) vers l'extérieur | le domaine |
| **Infrastructure** | `bfb_location.infrastructure` | les **adaptateurs** : API REST, SQLAlchemy, planificateur, horloge, assemblage | l'application et le domaine |

### Ports et adaptateurs : le vocabulaire

- Un **port** est une interface (une classe abstraite, `abc.ABC`), écrite avec les mots du métier, qui appartient à l'hexagone.
  - **Port d'entrée** : ce que l'application sait faire. Exemple : `ContratUseCases.creer(demande)`.
  - **Port de sortie** : ce dont l'application a besoin. Exemple : `VehiculeRepository.trouver_par_id(id)`, `Horloge.aujourdhui()`.
- Un **adaptateur** est le code technique branché sur un port.
  - **Adaptateur d'entrée** : il *appelle* un port. Une route REST traduit une requête HTTP en appel de cas d'usage ; le planificateur fait de même à partir d'une heure.
  - **Adaptateur de sortie** : il *réalise* un port. `VehiculeRepositorySql` traduit `trouver_par_id` en requête SQL.

## 2. Pourquoi ce choix (et pas une architecture en couches classique)

Dans l'architecture classique « route → service → repository → modèle ORM », le métier dépend de la base :
les objets métier *sont* les modèles de l'ORM, les services manipulent directement la session, et les règles
se retrouvent dispersées entre services, modèles et requêtes.

| Besoin exprimé par le sujet | Réponse de l'architecture hexagonale |
|---|---|
| « apporter un soin particulier à l'architecture » | une règle simple, vérifiable et vérifiée automatiquement : les dépendances vont vers l'intérieur |
| « faciliter les évolutions à venir » | changer de base, ajouter une interface graphique ou un bus de messages = ajouter un adaptateur, sans toucher au métier |
| des règles liées « au temps qui passe » | l'horloge est un port : les tests avancent le temps d'une ligne au lieu d'attendre des jours |
| des règles « encore toutes fraîches » qui vont bouger | les règles sont regroupées dans le domaine, testées en quelques millisecondes : on peut les modifier sans crainte |
| « être capable de présenter et justifier vos choix » | chaque module a un rôle unique et une place évidente |

**Le prix à payer** : davantage de classes (une classe métier `Client` *et* une classe de persistance
`ClientLigne`, plus la traduction entre les deux). Ce coût est assumé : c'est lui qui rend le métier indépendant.
Pour une application purement « formulaire sur une table », il ne serait pas justifié ; ici, avec une
machine à états, des règles temporelles et des règles entre agrégats, il l'est.

## 3. Le domaine

### Trois agrégats indépendants

`Client`, `Vehicule` et `Contrat` sont trois **agrégats** : chacun est chargé, modifié et enregistré comme un tout,
et protège lui-même ses règles (ses *invariants*).

- Un contrat référence son client et son véhicule **par leur identifiant** (`ClientId`, `VehiculeId`),
  pas par un lien objet. On peut ainsi manipuler un contrat sans charger la fiche du client.
- Les identifiants ont chacun leur type : un vérificateur de types (mypy, l'éditeur) signale un `VehiculeId`
  passé là où un `ClientId` est attendu, et deux identifiants de types différents ne sont jamais égaux.

### Des objets qui se défendent eux-mêmes

- **Pas d'attributs modifiables de l'extérieur.** Les attributs sont exposés en lecture seule (propriétés) ;
  l'état change par des actions nommées, qui vérifient que la transition est permise :
  `vehicule.declarer_en_panne()`, `contrat.demarrer()`, `contrat.annuler(motif)`.
  Impossible, par exemple, de remettre « en cours » un contrat terminé : `Contrat` lèvera une erreur.
- **Une machine à états en un seul endroit** : `EtatContrat.peut_passer_a(cible)`.
- **Des objets-valeurs** immuables (`dataclass(frozen=True)`) qui portent leurs propres contrôles et normalisations :
  `Periode` (fin ≥ début, chevauchement), `Immatriculation` et `NumeroPermis` (forme canonique), `Adresse`.
- **Un service du domaine**, le module `disponibilite`, pour la règle qui concerne à la fois un véhicule et plusieurs contrats.

### Des erreurs qui parlent métier

Le domaine lève quatre types d'erreurs (`DonneeInvalideException`, `IntrouvableException`, `ConflitException`,
`RegleMetierException`), sans jamais mentionner HTTP. La liste est **fermée** : la traduction en code HTTP
(`infrastructure/web/erreurs.py`) les énumère toutes, et un test échoue si une nouvelle famille d'erreurs
apparaît sans code HTTP attribué (`test_aucune_famille_d_erreur_metier_n_est_oubliee`).

## 4. L'application : les cas d'usage

Un service applicatif **orchestre** : il charge les objets, leur demande de faire le travail, les enregistre.
Exemple, la création d'un contrat (`ContratService.creer`) :

```mermaid
sequenceDiagram
    autonumber
    participant C as Route POST /contrats
    participant U as ContratUseCases (port)
    participant S as ContratService
    participant D as Domaine
    participant R as Référentiels (ports)

    C->>U: creer(demande)
    Note over U,S: une transaction s'ouvre
    U->>S: creer(demande)
    S->>R: le client existe-t-il ?
    S->>R: charger le véhicule EN LE VERROUILLANT
    S->>D: Contrat.creer(...) (dates valides ?)
    S->>R: contrats actifs du véhicule
    S->>D: disponibilite.verifier(...) (en panne ? déjà loué ?)
    alt la location commence aujourd'hui
        S->>D: contrat.demarrer() + vehicule.partir_en_location()
    end
    S->>R: enregistrer
    Note over U,S: la transaction est validée (ou entièrement annulée en cas d'erreur)
    U-->>C: contrat
```

### Les transactions, sans rien dans le métier

Les services applicatifs sont du Python pur : ils ne voient ni session, ni connexion, ni décorateur technique.
C'est l'assemblage (`infrastructure/config/assemblage.py`) qui les crée et les enveloppe dans un **proxy
transactionnel** (`transactionnel(port, service, transactions)`) : chaque appel à une méthode d'un port d'entrée
s'exécute dans une transaction, validée si tout va bien, annulée en entier sinon. Les référentiels SQL
récupèrent la session de la transaction en cours auprès du `GestionnaireTransactions`.

Conséquence pratique : un cas d'usage est **tout ou rien**. Une panne met à jour le véhicule *et* annule ses
contrats en attente, ou ne change rien du tout.

## 5. L'infrastructure : les adaptateurs

| Adaptateur | Sens | Rôle |
|---|---|---|
| `infrastructure.web` | entrée | routes FastAPI, objets JSON (`…Request`, `…Response`, pydantic), traduction des erreurs en *Problem Details* |
| `infrastructure.planification` | entrée | déclenche chaque nuit (et au démarrage) le cas d'usage « le temps qui passe » |
| `infrastructure.persistance` | sortie | tables SQLAlchemy (`…Ligne`), requêtes, transactions, migrations, traduction domaine ↔ base |
| `infrastructure.horloge` | sortie | `HorlogeSysteme` (vraie date, fuseau de Paris) ou `HorlogeReglable` (démonstration, tests) |
| `infrastructure.config` | — | paramètres, assemblage des cas d'usage et des transactions, création de l'application FastAPI |
| `infrastructure.demo` | entrée | jeu de données d'exemple, réglage de l'horloge (profil `demo` uniquement) |

Deux adaptateurs ne se connaissent jamais directement : l'API REST n'a pas accès à la persistance, et inversement.
Les erreurs de la base sont traduites par la persistance en erreurs neutres (`ConflitDeDonnees`,
`ModificationConcurrente`), que l'API sait présenter sans connaître SQLAlchemy.

### Des objets différents à chaque frontière

```
 JSON (API)            Domaine             Base de données
 ClientRequest  ──▶    Client     ──▶      ClientLigne
 ClientResponse ◀──               ◀──      (table client)
```

- Le format JSON est un **contrat avec les appelants** : il doit pouvoir rester stable quand le modèle interne évolue.
- Le schéma de la base est un **détail de stockage** : il doit pouvoir évoluer (index, colonnes techniques comme
  `version` ou `nom_normalise`) sans polluer le métier.

## 6. Robustesse : trois lignes de défense

Une règle comme « un véhicule est unique par son immatriculation » est protégée à trois niveaux :

1. **L'API** valide la forme de la requête et renvoie d'un coup tous les champs en erreur (confort de l'appelant).
2. **Le domaine et les cas d'usage** appliquent la règle métier et expliquent le refus (`IMMATRICULATION_DEJA_UTILISEE`).
3. **La base de données** porte une contrainte d'unicité : si deux demandes identiques arrivent au même instant
   et passent toutes deux l'étape 2, la base refuse la seconde.

### Les accès simultanés

| Risque | Parade |
|---|---|
| **Double réservation** : deux clients réservent le même véhicule au même instant, chacun vérifie la disponibilité avant que l'autre n'ait enregistré | **verrou pessimiste** sur le véhicule : les demandes passent l'une après l'autre. Avec SQLite, chaque cas d'usage prend le verrou d'écriture dès son début (`BEGIN IMMEDIATE`) ; sur PostgreSQL, la lecture du véhicule pose un `SELECT … FOR UPDATE`. Vérifié par `test_reservation_concurrente.py` : 8 demandes simultanées, 1 seule acceptée. |
| **Modification perdue** : deux opérations modifient le même contrat en même temps et l'une écrase l'autre | **verrou optimiste** (colonne `version`) : la seconde est refusée avec le code `MODIFICATION_CONCURRENTE` (`test_verrou_optimiste.py`) |
| **Doublons simultanés** (même client, même plaque) | contraintes d'unicité en base, traduites en erreur 409 |

## 7. L'architecture est testée

`tests/test_architecture.py` lit les instructions `import` de tout le code source (module `ast`, sans rien
exécuter) à chaque lancement des tests, et échoue si l'une de ces règles est enfreinte :

1. le domaine ne dépend que de lui-même et de la bibliothèque standard de Python ;
2. l'application ne dépend que du domaine et de la bibliothèque standard ;
3. rien ne dépend de l'infrastructure, sauf elle-même (et le lanceur `python -m bfb_location`) ;
4. les adaptateurs d'entrée passent par les ports, jamais par les services directement ;
5. l'API REST ne touche jamais à la base de données ;
6. la persistance ignore tout du web ;
7. seule la configuration instancie les services applicatifs.

L'architecture ne peut donc pas « s'éroder » silencieusement au fil des évolutions.

## 8. Faire évoluer l'application

| Évolution | Ce qu'il faut toucher | Ce qui ne bouge pas |
|---|---|---|
| Passer à PostgreSQL | l'URL (`BFB_BASE_DE_DONNEES`), le pilote, éventuellement un script de migration | domaine, cas d'usage, API |
| Ajouter une interface web ou mobile | rien : elle consomme l'API REST | tout |
| Recevoir des réservations par un bus de messages | un nouvel adaptateur d'entrée qui appelle `ContratUseCases` | domaine, cas d'usage |
| Prévenir le client par courriel quand son contrat est annulé | un port de sortie `Notification` et son adaptateur | le domaine |
| Ajouter une règle (ex. délai de grâce avant le retard) | `Contrat.est_en_retard_au` et ses tests | l'infrastructure |
| Ajouter un état de contrat | `EtatContrat` et sa table de transitions (le test de la machine à états signale ce qui doit être complété) | l'infrastructure, sauf la contrainte SQL |
| Facturer les retards | un nouvel agrégat et ses cas d'usage ; `date_retour_effective` est déjà enregistrée | l'existant |
