from datetime import date, datetime, time
from zoneinfo import ZoneInfo

from bfb_location.application.ports.entree import ActualisationContratsUseCase, Rapport
from bfb_location.infrastructure.planification import PlanificateurActualisation, prochain_passage

PARIS = ZoneInfo("Europe/Paris")
MINUIT_CINQ = time(0, 5)


def test_avant_l_heure_le_prochain_passage_est_le_jour_meme():
    assert prochain_passage(datetime(2026, 12, 1, 0, 2, tzinfo=PARIS), MINUIT_CINQ) == \
        datetime(2026, 12, 1, 0, 5, tzinfo=PARIS)


def test_apres_l_heure_ou_a_l_heure_pile_le_prochain_passage_est_le_lendemain():
    assert prochain_passage(datetime(2026, 12, 1, 14, 0, tzinfo=PARIS), MINUIT_CINQ) == \
        datetime(2026, 12, 2, 0, 5, tzinfo=PARIS)
    assert prochain_passage(datetime(2026, 12, 1, 0, 5, tzinfo=PARIS), MINUIT_CINQ) == \
        datetime(2026, 12, 2, 0, 5, tzinfo=PARIS)


def test_le_passage_change_de_mois_et_d_annee():
    assert prochain_passage(datetime(2026, 12, 31, 23, 0, tzinfo=PARIS), MINUIT_CINQ) == \
        datetime(2027, 1, 1, 0, 5, tzinfo=PARIS)


class ActualisationEspion(ActualisationContratsUseCase):
    def __init__(self, echoue: bool = False) -> None:
        self.appels = 0
        self.echoue = echoue

    def actualiser(self) -> Rapport:
        self.appels += 1
        if self.echoue:
            raise RuntimeError("base indisponible")
        return Rapport(date(2026, 12, 1), [], [], [])


def test_le_planificateur_rattrape_le_retard_des_le_demarrage():
    espion = ActualisationEspion()
    planificateur = PlanificateurActualisation(espion, MINUIT_CINQ, PARIS)

    planificateur.demarrer()
    planificateur.arreter()

    assert espion.appels == 1


def test_une_erreur_n_arrete_pas_le_planificateur(caplog):
    planificateur = PlanificateurActualisation(ActualisationEspion(echoue=True), MINUIT_CINQ, PARIS)

    planificateur.actualiser("test")  # ne lève pas

    assert "Échec de l'actualisation" in caplog.text


def test_le_passage_nocturne_se_declenche_a_l_heure_prevue():
    # On simule l'horloge : 00:04:59 puis 00:05:00, puis on arrête.
    instants = iter([datetime(2026, 12, 1, 0, 4, 59, tzinfo=PARIS), datetime(2026, 12, 1, 0, 5, tzinfo=PARIS)])
    espion = ActualisationEspion()
    planificateur = PlanificateurActualisation(espion, MINUIT_CINQ, PARIS)

    def maintenant(_fuseau):
        try:
            return next(instants)
        except StopIteration:
            planificateur._arret.set()
            return datetime(2026, 12, 1, 0, 5, tzinfo=PARIS)

    planificateur._maintenant = maintenant
    planificateur._boucle()

    assert espion.appels == 1
