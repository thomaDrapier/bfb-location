"""Erreurs techniques liées aux données, indépendantes de la technologie de stockage.

L'adaptateur de persistance traduit les erreurs propres à SQLAlchemy en ces deux erreurs ;
l'API REST les traduit à son tour en réponses HTTP. Ainsi l'API ne connaît pas SQLAlchemy,
et la persistance ne connaît pas HTTP : deux adaptateurs ne se parlent jamais directement.
"""


class ConflitDeDonnees(Exception):
    """Une contrainte de la base (unicité, clé étrangère, cohérence) a refusé l'écriture.

    Cela n'arrive que si deux demandes concurrentes ont passé en même temps les contrôles
    applicatifs : la base a tranché."""


class ModificationConcurrente(Exception):
    """La donnée a été modifiée par une autre opération entre sa lecture et son écriture
    (verrou optimiste) : l'écriture, fondée sur une lecture périmée, est refusée."""
