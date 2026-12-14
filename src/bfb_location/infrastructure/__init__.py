"""L'infrastructure : les adaptateurs techniques branchés sur les ports de l'application.

- ``web``           (entrée) : API REST FastAPI, format des erreurs ;
- ``planification`` (entrée) : passage quotidien du traitement « le temps qui passe » ;
- ``demo``          (entrée) : jeu de données et horloge de démonstration ;
- ``persistance``   (sortie) : SQLAlchemy, tables, traduction domaine ↔ base ;
- ``horloge``       (sortie) : vraie horloge / horloge réglable ;
- ``config``                 : paramètres, assemblage des cas d'usage, transactions.
"""
