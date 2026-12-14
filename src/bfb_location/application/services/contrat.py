"""Cas d'usage des contrats : réserver, annuler, restituer."""

from __future__ import annotations

from bfb_location.application.ports.entree import ContratUseCases, DemandeDeLocation
from bfb_location.application.ports.sortie import ClientRepository, ContratRepository, Horloge, VehiculeRepository
from bfb_location.domain import disponibilite
from bfb_location.domain.commun import IntrouvableException, requis
from bfb_location.domain.contrat import Contrat, ContratId, FiltreContrats, Periode

MOTIF_ANNULATION_PAR_DEFAUT = "Annulation à la demande du client"


class ContratService(ContratUseCases):

    def __init__(self, contrats: ContratRepository, clients: ClientRepository,
                 vehicules: VehiculeRepository, horloge: Horloge) -> None:
        self._contrats = contrats
        self._clients = clients
        self._vehicules = vehicules
        self._horloge = horloge

    def creer(self, demande: DemandeDeLocation) -> Contrat:
        client_id = requis(demande.client_id, "Le client")
        vehicule_id = requis(demande.vehicule_id, "Le véhicule")
        aujourdhui = self._horloge.aujourdhui()

        # 1. Le client doit exister.
        if self._clients.trouver_par_id(client_id) is None:
            raise IntrouvableException("CLIENT_INTROUVABLE", f"Aucun client ne porte l'identifiant {client_id}.")

        # 2. On charge le véhicule EN LE VERROUILLANT : deux réservations simultanées du même
        #    véhicule passent l'une après l'autre, jamais en même temps (pas de double réservation).
        vehicule = self._vehicules.trouver_par_id_avec_verrou(vehicule_id)
        if vehicule is None:
            raise IntrouvableException("VEHICULE_INTROUVABLE",
                                       f"Aucun véhicule ne porte l'identifiant {vehicule_id}.")

        # 3. Le domaine valide les dates, puis les règles « pas en panne » et « pas déjà loué ».
        periode = Periode(demande.date_debut, demande.date_fin)  # type: ignore[arg-type]
        contrat = Contrat.creer(client_id, vehicule.id, periode, aujourdhui)
        disponibilite.verifier(vehicule, periode, self._contrats.lister_actifs_du_vehicule(vehicule.id), aujourdhui)

        # 4. Une location qui commence aujourd'hui démarre tout de suite : le véhicule part avec le client.
        if contrat.doit_demarrer_au(aujourdhui):
            contrat.demarrer()
            vehicule.partir_en_location()
            self._vehicules.enregistrer(vehicule)
        return self._contrats.enregistrer(contrat)

    def trouver(self, id: ContratId) -> Contrat:
        contrat = self._contrats.trouver_par_id(id)
        if contrat is None:
            raise IntrouvableException("CONTRAT_INTROUVABLE", f"Aucun contrat ne porte l'identifiant {id}.")
        return contrat

    def rechercher(self, filtre: FiltreContrats) -> list[Contrat]:
        return self._contrats.rechercher(filtre)

    def annuler(self, id: ContratId, motif: str | None = None) -> Contrat:
        contrat = self.trouver(id)
        contrat.annuler(motif if motif is not None and motif.strip() else MOTIF_ANNULATION_PAR_DEFAUT)
        return self._contrats.enregistrer(contrat)

    def restituer(self, id: ContratId) -> Contrat:
        """Le client rend le véhicule. Le contrat (en cours ou en retard) est terminé et le véhicule
        redevient disponible, dans la même transaction."""
        contrat = self.trouver(id)
        vehicule = self._vehicules.trouver_par_id_avec_verrou(contrat.vehicule_id)
        if vehicule is None:
            raise IntrouvableException("VEHICULE_INTROUVABLE", f"Le véhicule du contrat {id} est introuvable.")
        # Les deux objets vérifient eux-mêmes que l'opération a un sens :
        # le contrat doit être en cours ou en retard, le véhicule doit être en location.
        contrat.terminer(self._horloge.aujourdhui())
        vehicule.revenir_de_location()
        self._vehicules.enregistrer(vehicule)
        return self._contrats.enregistrer(contrat)
