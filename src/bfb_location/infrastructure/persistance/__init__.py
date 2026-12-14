"""Adaptateur de sortie : persistance des agrégats dans une base SQL, avec SQLAlchemy.

- ``base``       : connexion à la base et transactions (une session par cas d'usage) ;
- ``migrations`` : création et évolution du schéma à partir des scripts SQL versionnés (dossier ``scripts``) ;
- ``lignes``     : l'image des tables (classes SQLAlchemy), distincte du modèle métier ;
- ``depots``     : les référentiels, qui traduisent domaine ↔ lignes de table.
"""
