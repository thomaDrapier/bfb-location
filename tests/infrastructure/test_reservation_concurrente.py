"""La règle « un véhicule ne peut être loué que par un seul client sur une période donnée » doit
tenir même quand plusieurs demandes arrivent exactement au même instant.

Sans le verrou posé sur le véhicule, chaque demande vérifierait la disponibilité avant que les
autres n'aient enregistré leur contrat : toutes passeraient, et le véhicule serait loué plusieurs
fois. Ce test lance huit réservations simultanées et vérifie qu'une seule aboutit.
"""

import threading
from concurrent.futures import ThreadPoolExecutor
from datetime import date, timedelta

from bfb_location.application.ports.entree import DemandeDeLocation, DonneesClient, DonneesVehicule
from bfb_location.domain.commun import ConflitException
from bfb_location.domain.contrat import FiltreContrats
from bfb_location.domain.vehicule import Motorisation

from .conftest import JOUR_J

DEMANDES_SIMULTANEES = 8


def test_huit_reservations_simultanees_du_meme_vehicule_une_seule_aboutit(api):
    c = api.contexte
    clio = c.vehicules.creer(DonneesVehicule("Renault", "Clio", Motorisation.ESSENCE, "Bleu", "AB-123-CD",
                                             date(2023, 6, 15)))
    demandeurs = [c.clients.creer(DonneesClient(f"Client{i}", "Test", date(1990, 1, 1), f"PERMIS00{i}",
                                                "1 rue du Test", "75001", "Paris", "France"))
                  for i in range(DEMANDES_SIMULTANEES)]

    # Chaque fil d'exécution attend le signal de départ, pour que toutes les demandes partent ensemble.
    depart = threading.Barrier(DEMANDES_SIMULTANEES)

    def demander(demandeur) -> str:
        depart.wait()
        try:
            c.contrats.creer(DemandeDeLocation(demandeur.id, clio.id, JOUR_J + timedelta(days=5),
                                               JOUR_J + timedelta(days=8)))
            return "ACCEPTEE"
        except ConflitException as refus:
            return refus.code

    with ThreadPoolExecutor(max_workers=DEMANDES_SIMULTANEES) as executeur:
        issues = [f.result(timeout=30) for f in [executeur.submit(demander, d) for d in demandeurs]]

    assert issues.count("ACCEPTEE") == 1
    assert issues.count("VEHICULE_DEJA_LOUE") == DEMANDES_SIMULTANEES - 1
    # En base, il n'y a bien qu'un seul contrat pour ce véhicule.
    assert len(c.contrats.rechercher(FiltreContrats(vehicule_id=clio.id))) == 1
