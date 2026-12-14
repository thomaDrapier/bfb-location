-- Schéma initial du BFB de location automobile.
--
-- Les règles d'unicité du sujet sont AUSSI posées ici, sous forme de contraintes : même si deux
-- demandes arrivent exactement au même instant et passent toutes les deux le contrôle applicatif,
-- la base refusera la seconde. C'est le dernier rempart.
--
-- La colonne « version » sert au verrouillage optimiste (détection de modifications simultanées).
--
-- SQL standard : le même script fonctionne avec SQLite (par défaut) et PostgreSQL.
-- Les identifiants sont des UUID rangés sous forme de texte (36 caractères).
-- Règle d'écriture des scripts : un point-virgule termine une instruction, jamais dans un commentaire.

CREATE TABLE client (
    id                  VARCHAR(36)  NOT NULL,
    version             INTEGER      NOT NULL,
    nom                 VARCHAR(100) NOT NULL,
    prenom              VARCHAR(100) NOT NULL,
    nom_normalise       VARCHAR(100) NOT NULL,
    prenom_normalise    VARCHAR(100) NOT NULL,
    date_naissance      DATE         NOT NULL,
    numero_permis       VARCHAR(20)  NOT NULL,
    adresse_rue         VARCHAR(255) NOT NULL,
    adresse_code_postal VARCHAR(10)  NOT NULL,
    adresse_ville       VARCHAR(100) NOT NULL,
    adresse_pays        VARCHAR(100) NOT NULL,
    CONSTRAINT pk_client PRIMARY KEY (id),
    -- Règle : un client est unique par son nom, son prénom et sa date de naissance.
    CONSTRAINT uk_client_identite UNIQUE (nom_normalise, prenom_normalise, date_naissance),
    -- Règle : deux clients distincts ne peuvent pas avoir le même numéro de permis.
    CONSTRAINT uk_client_permis UNIQUE (numero_permis)
);

CREATE TABLE vehicule (
    id               VARCHAR(36)  NOT NULL,
    version          INTEGER      NOT NULL,
    marque           VARCHAR(100) NOT NULL,
    modele           VARCHAR(100) NOT NULL,
    motorisation     VARCHAR(20)  NOT NULL,
    couleur          VARCHAR(50)  NOT NULL,
    immatriculation  VARCHAR(15)  NOT NULL,
    date_acquisition DATE         NOT NULL,
    etat             VARCHAR(20)  NOT NULL,
    CONSTRAINT pk_vehicule PRIMARY KEY (id),
    -- Règle : un véhicule est unique par son numéro d'immatriculation.
    CONSTRAINT uk_vehicule_immatriculation UNIQUE (immatriculation),
    CONSTRAINT ck_vehicule_etat CHECK (etat IN ('DISPONIBLE', 'EN_LOCATION', 'EN_PANNE'))
);

CREATE TABLE contrat (
    id                    VARCHAR(36)  NOT NULL,
    version               INTEGER      NOT NULL,
    client_id             VARCHAR(36)  NOT NULL,
    vehicule_id           VARCHAR(36)  NOT NULL,
    date_debut            DATE         NOT NULL,
    date_fin              DATE         NOT NULL,
    etat                  VARCHAR(20)  NOT NULL,
    date_retour_effective DATE,
    motif_cloture         VARCHAR(255),
    CONSTRAINT pk_contrat PRIMARY KEY (id),
    -- Un contrat lie toujours un client et un véhicule qui existent.
    CONSTRAINT fk_contrat_client FOREIGN KEY (client_id) REFERENCES client (id),
    CONSTRAINT fk_contrat_vehicule FOREIGN KEY (vehicule_id) REFERENCES vehicule (id),
    CONSTRAINT ck_contrat_periode CHECK (date_fin >= date_debut),
    CONSTRAINT ck_contrat_etat CHECK (etat IN ('EN_ATTENTE', 'EN_COURS', 'TERMINE', 'EN_RETARD', 'ANNULE'))
);

-- Recherches fréquentes : les contrats actifs d'un véhicule, les contrats d'un client, les contrats par état.
CREATE INDEX idx_contrat_vehicule_etat ON contrat (vehicule_id, etat);
CREATE INDEX idx_contrat_client ON contrat (client_id);
CREATE INDEX idx_contrat_etat ON contrat (etat);
