"""Adaptateur d'entrée REST (FastAPI).

Un contrôleur ne fait que trois choses : lire la requête HTTP, appeler le port d'entrée,
mettre le résultat en forme (JSON + code de statut). Il ne contient aucune règle métier et
ne connaît pas la base de données.
"""
