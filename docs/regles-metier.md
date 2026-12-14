# Règles métier

Ce document relie chaque phrase du sujet au code qui la réalise et aux tests qui la vérifient.
Il distingue les **règles du sujet** (R) des **règles proposées** (P), que le sujet invitait à ajouter
(« il est possible qu'il nous manque des règles, n'hésitez pas à en proposer »).

## 1. Le modèle

| Notion | Attributs | Attributs ajoutés par rapport au sujet |
|---|---|---|
| **Client** | nom, prénom, date de naissance, numéro de permis, adresse | identifiant technique ; adresse découpée en rue, code postal, ville, pays |
| **Véhicule** | marque, modèle, motorisation, couleur, immatriculation, date d'acquisition, état | identifiant technique |
| **Contrat** | identifiant, date de début, date de fin, état | client, véhicule, date de retour effective, motif de clôture |

États d'un véhicule : `DISPONIBLE`, `EN_LOCATION`, `EN_PANNE`.
États d'un contrat : `EN_ATTENTE`, `EN_COURS`, `TERMINE`, `EN_RETARD`, `ANNULE`.

```mermaid
stateDiagram-v2
    direction LR
    [*] --> EN_ATTENTE : création
    EN_ATTENTE --> EN_COURS : la date de début arrive
    EN_ATTENTE --> ANNULE : annulation, panne,\nvéhicule non rendu
    EN_COURS --> TERMINE : restitution
    EN_COURS --> EN_RETARD : date de fin dépassée
    EN_RETARD --> TERMINE : restitution
    TERMINE --> [*]
    ANNULE --> [*]
```

```mermaid
stateDiagram-v2
    direction LR
    [*] --> DISPONIBLE : entrée au parc
    DISPONIBLE --> EN_LOCATION : un contrat démarre
    EN_LOCATION --> DISPONIBLE : restitution
    DISPONIBLE --> EN_PANNE : panne déclarée
    EN_LOCATION --> EN_PANNE : panne déclarée
    EN_PANNE --> DISPONIBLE : remise en service
```

## 2. Les règles du sujet

| # | Règle du sujet | Où elle est codée | Tests (dossier `tests/`) |
|---|---|---|---|
| **R1** | Un client doit être unique (nom, prénom, date de naissance) | `ClientService._verifier_unicite` ; comparaison sans casse ni accents (`commun.cle_de_comparaison`) ; contrainte SQL `uk_client_identite` | `test_client_service`, `test_client_api`, `test_contraintes_base_de_donnees` |
| **R2** | Deux clients distincts ne peuvent pas avoir le même numéro de permis | objet-valeur `NumeroPermis` (forme canonique) ; `ClientService._verifier_unicite` ; contrainte SQL `uk_client_permis` | `domain/test_client`, `test_client_service`, `test_client_api`, `test_contraintes_base_de_donnees` |
| **R3** | Un véhicule doit être unique (immatriculation) | objet-valeur `Immatriculation` (forme canonique) ; `VehiculeService._verifier_unicite` ; contrainte SQL `uk_vehicule_immatriculation` | `domain/test_vehicule`, `test_vehicule_service`, `test_vehicule_api`, `test_contraintes_base_de_donnees` |
| **R4** | Un client peut louer plusieurs véhicules sur la même période ; un véhicule ne peut être loué que par un seul client sur une période donnée | `Periode.chevauche` ; `Contrat.occupe_le_vehicule_sur` ; `disponibilite.verifier` ; verrou du véhicule dans `ContratService.creer` | `test_periode`, `test_disponibilite`, `test_contrat_service`, `test_parcours_location_api`, `test_reservation_concurrente` |
| **R5** | Les véhicules « en panne » ne peuvent pas être loués | `disponibilite.verifier` ; `Vehicule.partir_en_location` | `test_disponibilite`, `test_contrat_service`, `test_parcours_location_api` |
| **R6** | Si un véhicule est déclaré en panne, ses contrats en attente sont annulés automatiquement | `VehiculeService.declarer_en_panne` (véhicule et contrats dans la même transaction) | `test_vehicule_service`, `test_parcours_location_api` |
| **R7** | Véhicule non ramené à la date de fin : contrat « en retard ». Si le retard empêche le démarrage du contrat suivant : celui-ci est « annulé » | `ActualisationContratsService` ; `Contrat.est_en_retard_au`, `Contrat.doit_demarrer_au` ; déclenché par `PlanificateurActualisation` | `domain/test_contrat`, `test_actualisation_contrats_service`, `test_parcours_location_api` |

### Comment R7 fonctionne concrètement

Le traitement « le temps qui passe » s'exécute chaque nuit à 00 h 05, à chaque démarrage de l'application,
et à la demande (`POST /api/v1/contrats/actualisation`). Il ne regarde que la date du jour et l'état des contrats :

1. chaque contrat **en attente** dont la date de début est arrivée :
   - **démarre** si le véhicule est au parc (contrat `EN_COURS`, véhicule `EN_LOCATION`) ;
   - est **annulé** si le véhicule n'est pas revenu, c'est-à-dire si le contrat précédent est en retard ;
2. chaque contrat **en cours** dont la date de fin est dépassée passe **en retard**.

Exemple : Marie loue la Clio du 1er au 4 ; Karim l'a réservée du 7 au 10.

| Date | Ce qui se passe |
|---|---|
| le 4 | dernier jour prévu : Marie est encore dans les temps |
| le 5 | la Clio n'est pas rentrée : le contrat de Marie passe `EN_RETARD` |
| le 5 et le 6 | le contrat de Karim reste `EN_ATTENTE` : il n'a pas encore commencé |
| le 7 | le contrat de Karim devrait démarrer mais la Clio n'est pas là : il passe `ANNULE` |
| si Marie rend la Clio le 6 | son contrat passe `TERMINE`, et le 7 celui de Karim démarre normalement |

Le traitement est **idempotent** : le relancer le même jour ne change rien. Après un arrêt de plusieurs
jours, un seul passage rattrape tout (test `test_apres_plusieurs_jours_d_arret…`).

## 3. Les règles proposées

| # | Règle proposée | Pourquoi | Où |
|---|---|---|---|
| **P1** | Un client doit avoir **au moins 18 ans** | il faut être majeur pour signer un contrat | `Client.AGE_MINIMUM` |
| **P2** | La date de fin ne précède pas la date de début ; **pas de contrat dans le passé** | cohérence élémentaire des dates | `Periode`, `Contrat.creer` |
| **P3** | Les deux dates sont **incluses** : un véhicule rendu le 10 ne repart que le 11 | laisse la journée du retour pour le contrôle et le nettoyage ; lève toute ambiguïté sur le chevauchement | `Periode.chevauche` |
| **P4** | Un contrat **démarre automatiquement** à sa date de début (immédiatement s'il commence aujourd'hui) | le sujet parle du « démarrage du contrat suivant » sans action humaine | `ContratService.creer`, `ActualisationContratsService` |
| **P5** | Une panne **pendant** la location clôture le contrat en cours à la date du jour | le client ne peut plus utiliser le véhicule ; un véhicule en panne n'a ainsi jamais de contrat actif | `VehiculeService.declarer_en_panne` |
| **P6** | Seul un contrat **en attente** peut être annulé | un véhicule déjà parti doit être restitué, pas « annulé » | `EtatContrat.peut_passer_a` |
| **P7** | La **restitution** termine le contrat, libère le véhicule et enregistre la date de retour réelle | sans elle, impossible de distinguer un retour à l'heure d'un retard ; un véhicule rendu en avance redevient louable | `ContratService.restituer` |
| **P8** | Un contrat en retard bloque le véhicule **jusqu'à aujourd'hui inclus** | on ne peut pas louer aujourd'hui un véhicule qui n'est pas rentré ; une réservation future reste possible (et sera annulée par R7 si le retard dure) | `Contrat.occupe_le_vehicule_sur` |
| **P9** | Un client ou un véhicule qui a des contrats **ne peut pas être supprimé** | on ne détruit pas l'historique des locations | `ClientService.supprimer`, `VehiculeService.supprimer` |
| **P10** | Les saisies sont **normalisées** avant comparaison : « DUPONT » = « Dupont », « ab 123 cd » = « AB-123-CD » | sans cela, les règles d'unicité R1 à R3 se contournent par une simple différence de saisie | `commun.cle_de_comparaison`, `NumeroPermis`, `Immatriculation` |

## 4. Questions à poser au métier

Ces points ont reçu une réponse raisonnable par défaut, mais c'est au métier de trancher :

1. **Panne en cours de location (P5)** : faut-il proposer un véhicule de remplacement plutôt que clôturer le contrat ?
2. **Contrat annulé à cause d'un retard (R7)** : faut-il chercher automatiquement un véhicule équivalent avant d'annuler ?
3. **Tolérance de retard** : le retard se compte-t-il dès le lendemain, ou après un délai de grâce ? Faut-il gérer une heure de restitution ?
4. **Conditions de location (P1)** : âge minimum plus élevé pour certaines catégories ? ancienneté du permis ?
5. **Information du client** : faut-il prévenir (courriel, SMS) le client dont le contrat est annulé automatiquement ?
6. **Retard et facturation** : des pénalités sont-elles dues ? (la date de retour effective est déjà conservée pour cela)
