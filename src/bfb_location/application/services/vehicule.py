"""Cas d'usage des véhicules : gestion du parc, pannes et recherche de disponibilités."""

from __future__ import annotations

from collections import defaultdict

from bfb_location.application.ports.entree import DonneesVehicule, ResultatPanne, VehiculeUseCases
from bfb_location.application.ports.sortie import ContratRepository, Horloge, VehiculeRepository
from bfb_location.domain import disponibilite
from bfb_location.domain.commun import ConflitException, IntrouvableException, RegleMetierException
from bfb_location.domain.contrat import Contrat, EtatContrat, Periode
from bfb_location.domain.vehicule import EtatVehicule, Immatriculation, Vehicule, VehiculeId

MOTIF_PANNE_AVANT_DEPART = "Véhicule déclaré en panne avant le début de la location"
MOTIF_PANNE_PENDANT_LOCATION = "Véhicule déclaré en panne pendant la location"


class VehiculeService(VehiculeUseCases):

    def __init__(self, vehicules: VehiculeRepository, contrats: ContratRepository, horloge: Horloge) -> None:
        self._vehicules = vehicules
        self._contrats = contrats
        self._horloge = horloge

    def creer(self, donnees: DonneesVehicule) -> Vehicule:
        vehicule = Vehicule.creer(donnees.marque, donnees.modele, donnees.motorisation, donnees.couleur,
                                  Immatriculation(donnees.immatriculation), donnees.date_acquisition,  # type: ignore[arg-type]
                                  self._horloge.aujourdhui())
        self._verifier_unicite(vehicule)
        return self._vehicules.enregistrer(vehicule)

    def modifier(self, id: VehiculeId, donnees: DonneesVehicule) -> Vehicule:
        vehicule = self.trouver(id)
        vehicule.modifier(donnees.marque, donnees.modele, donnees.motorisation, donnees.couleur,
                          Immatriculation(donnees.immatriculation), donnees.date_acquisition,  # type: ignore[arg-type]
                          self._horloge.aujourdhui())
        self._verifier_unicite(vehicule)
        return self._vehicules.enregistrer(vehicule)

    def trouver(self, id: VehiculeId) -> Vehicule:
        vehicule = self._vehicules.trouver_par_id(id)
        if vehicule is None:
            raise _introuvable(id)
        return vehicule

    def lister(self, etat: EtatVehicule | None = None) -> list[Vehicule]:
        return self._vehicules.lister_tous() if etat is None else self._vehicules.lister_par_etat(etat)

    def lister_louables(self, periode: Periode) -> list[Vehicule]:
        aujourdhui = self._horloge.aujourdhui()
        # On charge tous les contrats actifs en une seule requête, puis on les range par véhicule.
        contrats_par_vehicule: dict[VehiculeId, list[Contrat]] = defaultdict(list)
        for contrat in self._contrats.lister_actifs():
            contrats_par_vehicule[contrat.vehicule_id].append(contrat)
        return [vehicule for vehicule in self._vehicules.lister_tous()
                if disponibilite.est_louable(vehicule, periode, contrats_par_vehicule[vehicule.id], aujourdhui)]

    def declarer_en_panne(self, id: VehiculeId) -> ResultatPanne:
        """Règle du sujet : « si un véhicule est déclaré en panne, les contrats associés qui seraient
        en attente doivent être annulés automatiquement ».

        Règle proposée en complément : si la panne survient *pendant* une location, le contrat en
        cours (ou en retard) est clôturé à la date du jour, puisque le client ne peut plus utiliser
        le véhicule. Ainsi un véhicule en panne n'a jamais de contrat actif.

        Le véhicule et ses contrats sont modifiés dans la même transaction : soit tout est
        enregistré, soit rien ne l'est.
        """
        vehicule = self._vehicules.trouver_par_id_avec_verrou(id)
        if vehicule is None:
            raise _introuvable(id)
        vehicule.declarer_en_panne()
        self._vehicules.enregistrer(vehicule)

        aujourdhui = self._horloge.aujourdhui()
        annules: list[Contrat] = []
        interrompus: list[Contrat] = []
        for contrat in self._contrats.lister_actifs_du_vehicule(id):
            if contrat.etat is EtatContrat.EN_ATTENTE:
                contrat.annuler(MOTIF_PANNE_AVANT_DEPART)
                annules.append(self._contrats.enregistrer(contrat))
            else:
                contrat.terminer(aujourdhui, MOTIF_PANNE_PENDANT_LOCATION)
                interrompus.append(self._contrats.enregistrer(contrat))
        return ResultatPanne(vehicule, annules, interrompus)

    def remettre_en_service(self, id: VehiculeId) -> Vehicule:
        vehicule = self._vehicules.trouver_par_id_avec_verrou(id)
        if vehicule is None:
            raise _introuvable(id)
        vehicule.remettre_en_service()
        return self._vehicules.enregistrer(vehicule)

    def supprimer(self, id: VehiculeId) -> None:
        vehicule = self.trouver(id)
        if self._contrats.existe_pour_vehicule(id):
            raise RegleMetierException(
                "VEHICULE_AVEC_CONTRATS",
                f"Le véhicule {vehicule.immatriculation} possède des contrats : il ne peut pas être supprimé.")
        self._vehicules.supprimer(id)

    def _verifier_unicite(self, vehicule: Vehicule) -> None:
        """Règle du sujet : « un véhicule doit être unique (par son numéro d'immatriculation) »."""
        existant = self._vehicules.trouver_par_immatriculation(vehicule.immatriculation)
        if existant is not None and existant.id != vehicule.id:
            raise ConflitException("IMMATRICULATION_DEJA_UTILISEE",
                                   f"Un véhicule immatriculé {vehicule.immatriculation} existe déjà.")


def _introuvable(id: VehiculeId) -> IntrouvableException:
    return IntrouvableException("VEHICULE_INTROUVABLE", f"Aucun véhicule ne porte l'identifiant {id}.")
