"""BFB – gestion des locations automobiles.

Le paquet suit une architecture hexagonale (ports et adaptateurs) :

- ``domain``         : le métier, en Python pur (aucune dépendance) ;
- ``application``    : les cas d'usage et leurs ports (interfaces) ;
- ``infrastructure`` : la technique (API REST, base de données, horloge, planification).

Les dépendances vont toujours vers l'intérieur : ``infrastructure → application → domain``.
Le test ``tests/test_architecture.py`` fait échouer la suite si cette règle est enfreinte.
"""

__version__ = "1.0.0"
