# Journal des décisions

Chaque décision structurante est consignée ici avec son contexte, les alternatives envisagées et ses conséquences.
C'est le document à relire avant la soutenance : il répond à la question « pourquoi avez-vous fait ce choix ? ».

| # | Décision | En une phrase |
|---|---|---|
| [D-001](#d-001--java-et-spring-boot) | Java 21+ et Spring Boot 4 | le socle le plus répandu pour un back-end métier |
| [D-002](#d-002--architecture-hexagonale-dans-un-seul-module-vérifiée-par-des-tests) | Architecture hexagonale, un seul module, vérifiée par ArchUnit | le métier ne dépend de rien, et un test le garantit |
| [D-003](#d-003--un-modèle-métier-distinct-des-tables) | Modèle métier distinct des tables | le domaine n'est pas annoté JPA |
| [D-004](#d-004--le-vocabulaire-du-métier-dans-le-code) | Vocabulaire métier en français dans le code | le code se lit comme le sujet |
| [D-005](#d-005--des-dates-à-la-journée-bornes-incluses) | Dates à la journée, bornes incluses | fidèle au sujet, sans ambiguïté |
| [D-006](#d-006--une-machine-à-états-explicite-et-des-actions-nommées) | Machine à états explicite, actions nommées | aucune transition impossible |
| [D-007](#d-007--le-temps-qui-passe--une-horloge-injectée-et-un-traitement-idempotent) | Horloge injectée + traitement planifié idempotent | le temps devient testable |
| [D-008](#d-008--accès-simultanés--trois-protections-complémentaires) | Verrou pessimiste, verrou optimiste, contraintes SQL | pas de double réservation |
| [D-009](#d-009--des-transactions-posées-par-linfrastructure) | Transactions posées par l'infrastructure | cas d'usage « tout ou rien », sans annotation dans le métier |
| [D-010](#d-010--base-h2-et-schéma-versionné-par-flyway) | H2 + Flyway | zéro installation, schéma maîtrisé |
| [D-011](#d-011--des-identifiants-uuid-générés-par-lapplication) | Identifiants UUID générés par l'application | un objet a son identité dès sa création |
| [D-012](#d-012--des-erreurs-normalisées-avec-un-code-stable) | Erreurs *Problem Details* avec code stable | des erreurs exploitables par un programme |
| [D-013](#d-013--orchestration-directe-entre-agrégats) | Orchestration directe entre agrégats | simple et lisible ; événements possibles plus tard |
| [D-014](#d-014--périmètre--ce-qui-na-pas-été-fait) | Périmètre | ni authentification, ni pagination, ni interface graphique |
| [D-015](#d-015--un-profil-de-démonstration-séparé) | Profil `demo` séparé | les outils de démonstration n'existent pas en configuration normale |

---

## D-001 · Java et Spring Boot

**Contexte.** Le sujet demande un BFB (un back-end exposant une API) et laisse le choix des technologies.

**Décision.** Java (niveau de langage 21, compatible avec tout JDK plus récent) et Spring Boot 4.1 ; construction par Maven, fourni avec son *wrapper*.

**Alternatives écartées.** Node.js/NestJS ou .NET : tout aussi capables, mais Java/Spring est le socle le plus courant pour ce type d'application d'entreprise, donc le plus facile à faire relire et à défendre.

**Conséquences.** Aucun outil à installer hormis un JDK. Les fonctions récentes du langage sont utilisées là où elles rendent le code plus sûr : `record` pour les objets-valeurs, classes scellées et `switch` exhaustif pour les erreurs et les états.

## D-002 · Architecture hexagonale dans un seul module, vérifiée par des tests

**Contexte.** L'architecture est le critère principal de la soutenance ; les règles métier sont appelées à évoluer.

**Décision.** Architecture hexagonale en trois paquets (`domain`, `application`, `infrastructure`) dans un unique module Maven. Le sens des dépendances est vérifié par `ArchitectureTest` (ArchUnit).

**Alternatives écartées.**
- *Couches classiques* (contrôleur → service → repository → entité JPA) : plus rapide à écrire, mais le métier y dépend de la base et du framework.
- *Plusieurs modules Maven* (un par couche) : la garantie est donnée par le compilateur, mais le projet devient plus lourd à lancer et à expliquer. Le test ArchUnit apporte la même garantie pour un coût moindre.

**Conséquences.** Plus de classes qu'en couches classiques. En échange : un domaine testable en millisecondes, des adaptateurs remplaçables, une architecture qui ne peut pas se dégrader sans que le build échoue. Détails dans [architecture.md](architecture.md).

## D-003 · Un modèle métier distinct des tables

**Décision.** Les classes du domaine (`Client`, `Vehicule`, `Contrat`) ne portent aucune annotation JPA. La persistance a ses propres classes (`ClientEntity`…) et traduit dans les deux sens.

**Alternative écartée.** Annoter directement le domaine avec JPA : moins de code, mais JPA impose alors ses contraintes au métier (constructeur vide, champs modifiables, types simples) et le domaine dépend d'une technologie.

**Conséquences.** Une traduction à écrire et à maintenir par agrégat (une trentaine de lignes). Les colonnes purement techniques (`version`, `nom_normalise`) restent hors du métier.

## D-004 · Le vocabulaire du métier dans le code

**Décision.** Les notions et les actions métier sont nommées en français, avec les mots du sujet : `Contrat`, `declarerEnPanne()`, `EN_RETARD`. Les termes techniques consacrés restent en anglais (`Controller`, `Repository`, `UseCase`). Les commentaires sont en français.

**Pourquoi.** Le code se relit avec le sujet sous les yeux, sans traduction mentale ni risque de contresens (« pending » ou « waiting » pour « en attente » ?). C'est le principe du *langage omniprésent* : les mêmes mots dans la bouche du métier et dans le code.

## D-005 · Des dates à la journée, bornes incluses

**Contexte.** Le sujet parle de « date de début » et de « date de fin ».

**Décision.** `LocalDate` (pas d'heure). Une période inclut ses deux bornes : un véhicule rendu le 10 est relouable à partir du 11. Un contrat est en retard à partir du lendemain de sa date de fin.

**Alternative écartée.** Gérer des heures de prise en charge et de restitution : plus réaliste, mais absent du sujet, et cela ouvre des questions non tranchées (heures d'ouverture, délai de remise en état).

**Conséquences.** Le modèle `Periode` isole ce choix : passer à des dates-heures ne toucherait que cet objet-valeur et les règles qui l'utilisent. La date du jour est calculée dans le fuseau de l'entreprise (`Europe/Paris`), pas dans celui du serveur.

## D-006 · Une machine à états explicite et des actions nommées

**Décision.** Les transitions autorisées d'un contrat sont décrites en un seul endroit (`EtatContrat.peutPasserA`). L'état ne se modifie jamais directement : ni *setter* dans le domaine, ni `PUT … { "etat": … }` dans l'API. On passe par des actions : `POST /contrats/{id}/annulation`, `/restitution`, `POST /vehicules/{id}/panne`…

**Alternative écartée.** Une API « CRUD » où l'appelant écrit l'état qu'il veut : elle reporterait sur chaque client de l'API la responsabilité de connaître les transitions permises.

**Conséquences.** Aucun état incohérent ne peut être enregistré. L'état d'un véhicule (`EN_LOCATION`, `DISPONIBLE`) est toujours la conséquence de ce qui arrive à ses contrats.

## D-007 · Le temps qui passe : une horloge injectée et un traitement idempotent

**Contexte.** Le sujet demande de gérer des cas « liés au temps qui passe » : retard, annulation du contrat suivant.

**Décision.**
1. Le code ne lit jamais l'horloge du système : il demande la date à un port, `Horloge`.
2. Un cas d'usage unique, `ActualisationContratsUseCase`, applique les effets du temps. Il est déclenché chaque nuit (00 h 05), à chaque démarrage, et à la demande par l'API.
3. Il est **idempotent** : il ne s'appuie que sur la date du jour et l'état des contrats.

**Alternatives écartées.**
- *Calculer l'état à chaque lecture* (un contrat « en cours » dont la fin est dépassée est affiché « en retard ») : pas de traitement planifié, mais l'état stocké devient faux, les recherches par état se compliquent et l'annulation du contrat suivant resterait à déclencher.
- *Programmer une tâche par contrat* à sa date de fin : précis, mais fragile (tâches perdues au redémarrage).

**Conséquences.** Les tests simulent des jours entiers en une ligne. Une panne du serveur pendant plusieurs jours est rattrapée en un seul passage. Limite : le traitement s'exécute dans une seule transaction ; si elle échoue, rien n'est appliqué et tout sera repris au passage suivant.

## D-008 · Accès simultanés : trois protections complémentaires

**Contexte.** Sans précaution, deux réservations simultanées du même véhicule vérifient chacune la disponibilité avant que l'autre n'ait enregistré son contrat : le véhicule est loué deux fois.

**Décision.**
1. **Verrou pessimiste** sur le véhicule (`SELECT … FOR UPDATE`) dans tous les cas d'usage qui touchent à ses contrats : ils s'exécutent l'un après l'autre.
2. **Verrou optimiste** (colonne `version`) sur toutes les tables : une écriture fondée sur une donnée périmée est refusée.
3. **Contraintes SQL** d'unicité et d'intégrité : dernier rempart contre les doublons simultanés.

**Alternatives écartées.**
- *Isolation SERIALIZABLE* : protège tout, mais ralentit toutes les transactions et provoque des échecs à rejouer.
- *Contrainte d'exclusion* sur les périodes (PostgreSQL) : très élégante, mais propre à un moteur de base, et la règle sortirait du domaine.

**Conséquences.** Vérifié par `ReservationConcurrenteTest` (8 réservations simultanées : 1 acceptée ; 6 sans le verrou) et `VerrouOptimisteTest`.

## D-009 · Des transactions posées par l'infrastructure

**Décision.** Les services applicatifs n'ont aucune annotation. `CasUsageConfiguration` les instancie et enveloppe chacun dans un proxy qui ouvre une transaction par appel de cas d'usage.

**Alternative écartée.** Annoter les services avec `@Service` et `@Transactional` : c'est l'usage le plus courant et il est tout à fait acceptable, mais il fait dépendre la couche application de Spring. Le proxy coûte une vingtaine de lignes et garde l'hexagone strictement indépendant.

**Conséquences.** Un cas d'usage est atomique : il réussit entièrement ou ne change rien. L'assemblage de l'application est lisible en un seul fichier.

## D-010 · Base H2 et schéma versionné par Flyway

**Décision.** Base relationnelle H2 embarquée (fichier `data/` par défaut, mémoire pour la démonstration et les tests). Le schéma est créé par un script SQL versionné (Flyway) ; Hibernate se contente de vérifier qu'il correspond (`ddl-auto=validate`).

**Alternatives écartées.**
- *PostgreSQL dans Docker* : plus proche d'une production, mais impose une installation à quiconque veut lancer le projet. Le script SQL est écrit en SQL standard pour que la bascule soit simple.
- *Laisser Hibernate créer les tables* (`ddl-auto=update`) : pratique, mais le schéma n'est plus maîtrisé ni versionné, et les contraintes métier (unicité, `CHECK`) n'y figureraient pas.

**Conséquences.** `mvnw spring-boot:run` suffit. Toute évolution du schéma passe par un nouveau script `V2__…sql`.

## D-011 · Des identifiants UUID générés par l'application

**Décision.** Chaque agrégat reçoit un UUID à sa création, dans le domaine, enveloppé dans un type dédié (`ClientId`, `VehiculeId`, `ContratId`).

**Alternative écartée.** Un compteur généré par la base : plus lisible, mais l'objet n'a pas d'identité tant qu'il n'est pas enregistré, et les identifiants deviennent devinables (`/contrats/42`, `/contrats/43`…).

**Conséquences.** Les identifiants sont longs. Si le métier veut un numéro de contrat lisible (« C-2026-00042 »), ce sera un attribut supplémentaire, distinct de l'identifiant technique.

## D-012 · Des erreurs normalisées, avec un code stable

**Décision.** Toutes les erreurs sont renvoyées au format *Problem Details* (RFC 9457), avec un champ `code` (`VEHICULE_DEJA_LOUE`…). Le domaine lève quatre familles d'erreurs, traduites en 400, 404, 409 et 422 par un unique `GestionnaireErreurs`.

**Pourquoi.** Un programme appelant réagit au `code`, qui ne changera pas ; un humain lit le `detail`, qui peut être reformulé. Les erreurs imprévues ne laissent fuir aucun détail technique.

## D-013 · Orchestration directe entre agrégats

**Contexte.** Une panne (agrégat `Vehicule`) a des conséquences sur des contrats (agrégat `Contrat`).

**Décision.** Le cas d'usage `declarerEnPanne` modifie le véhicule puis ses contrats, dans la même transaction.

**Alternative écartée.** Publier un *événement de domaine* « véhicule déclaré en panne » auquel réagirait la gestion des contrats : plus découplé, utile si les réactions se multiplient (prévenir le client, commander un dépannage…), mais c'est une indirection de plus à comprendre pour deux agrégats et une seule réaction.

**Conséquences.** Le déroulement se lit de haut en bas dans une seule méthode. Si les réactions à une panne se multiplient, passer aux événements sera une évolution locale du cas d'usage.

## D-014 · Périmètre : ce qui n'a pas été fait

| Sujet | Pourquoi ce n'est pas fait | Comment l'ajouter |
|---|---|---|
| Authentification, droits | absent du sujet | Spring Security (OAuth 2 / OpenID Connect) devant l'API |
| Pagination, tri | inutile à l'échelle du TP | paramètres `page` et `taille` sur les listes |
| Interface graphique | un BFB est un back-end ; Swagger UI suffit pour l'essayer | une application web consommant l'API |
| Tarifs, facturation, pénalités | absent du sujet | nouvel agrégat ; `dateRetourEffective` est déjà conservée |
| Notifications au client | absent du sujet | port de sortie `Notification` |
| Recherche de disponibilités optimisée | le calcul se fait en mémoire, suffisant ici | une requête SQL dédiée dans l'adaptateur de persistance |

## D-015 · Un profil de démonstration séparé

**Décision.** L'horloge réglable, le jeu de données d'exemple et la console SQL ne sont actifs qu'avec le profil `demo`. En configuration normale, ces composants ne sont même pas créés (`/api/v1/demo/horloge` répond 404), ce que vérifie `BfbLocationApplicationTests`.

**Pourquoi.** Pouvoir changer la date d'une application est indispensable pour démontrer les retards en soutenance, et inacceptable en production.
