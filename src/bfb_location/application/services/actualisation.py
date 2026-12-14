"""Cas d'usage « le temps qui passe » : démarre, met en retard ou annule les contrats selon la date du jour."""

from __future__ import annotations

from bfb_location.application.ports.entree import ActualisationContratsUseCase, Rapport
from bfb_location.application.ports.sortie import ContratRepository, Horloge, VehiculeRepository
from bfb_location.domain.contrat import Contrat, EtatContrat

MOTIF_VEHICULE_NON_RESTITUE = "Véhicule non restitué à temps : le contrat précédent est en retard"
MOTIF_VEHICULE_EN_PANNE = "Véhicule en panne à la date de début de la location"
MOTIF_VEHICULE_INTROUVABLE = "Véhicule introuvable à la date de début de la location"


class ActualisationContratsService(ActualisationContratsUseCase):
    """Le traitement est **idempotent** : il ne regarde que la date du jour et l'état actuel des
    contrats. On peut le relancer autant de fois que l'on veut (après une panne du serveur, par
    exemple) : il rattrape ce qui devait être fait et ne refait rien d'autre."""

    def __init__(self, contrats: ContratRepository, vehicules: VehiculeRepository, horloge: Horloge) -> None:
        self._contrats = contrats
        self._vehicules = vehicules
        self._horloge = horloge

    def actualiser(self) -> Rapport:
        aujourdhui = self._horloge.aujourdhui()
        demarres: list[Contrat] = []
        annules: list[Contrat] = []
        passes_en_retard: list[Contrat] = []

        # Étape 1 : les contrats en attente dont la date de début est arrivée (du plus ancien au plus récent).
        for contrat in self._contrats.lister_par_etat(EtatContrat.EN_ATTENTE):
            if contrat.doit_demarrer_au(aujourdhui):
                self._demarrer_ou_annuler(contrat, demarres, annules)

        # Étape 2 : les contrats en cours dont la date de fin est dépassée.
        # Règle du sujet : « si un client ne ramène pas le véhicule avant la date de fin du contrat,
        # le contrat doit passer au statut en retard ».
        for contrat in self._contrats.lister_par_etat(EtatContrat.EN_COURS):
            if contrat.est_en_retard_au(aujourdhui):
                contrat.marquer_en_retard()
                passes_en_retard.append(self._contrats.enregistrer(contrat))

        return Rapport(aujourdhui, demarres, passes_en_retard, annules)

    def _demarrer_ou_annuler(self, contrat: Contrat, demarres: list[Contrat], annules: list[Contrat]) -> None:
        """Le jour du départ est arrivé : le contrat démarre si le véhicule est bien au parc.

        Règle du sujet : « si [un] retard s'éternise et empêche le démarrage du contrat suivant,
        celui-ci doit passer au statut annulé ». Concrètement : le véhicule est encore chez le
        client précédent (état « en location »), donc on ne peut pas le remettre au suivant.
        """
        vehicule = self._vehicules.trouver_par_id_avec_verrou(contrat.vehicule_id)
        if vehicule is not None and vehicule.est_disponible:
            contrat.demarrer()
            vehicule.partir_en_location()
            self._vehicules.enregistrer(vehicule)
            demarres.append(self._contrats.enregistrer(contrat))
            return
        if vehicule is None:
            motif = MOTIF_VEHICULE_INTROUVABLE
        elif vehicule.est_en_panne:
            motif = MOTIF_VEHICULE_EN_PANNE
        else:
            motif = MOTIF_VEHICULE_NON_RESTITUE
        contrat.annuler(motif)
        annules.append(self._contrats.enregistrer(contrat))
