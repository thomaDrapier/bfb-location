"""Démarre le serveur : ``python -m bfb_location [--profil demo] [--port 8080]``."""

from __future__ import annotations

import argparse
import logging
import os

import uvicorn

from bfb_location.infrastructure.config.application import creer_application
from bfb_location.infrastructure.config.parametres import PROFILS, Parametres


def main() -> None:
    lecteur = argparse.ArgumentParser(prog="bfb-location", description="BFB – gestion des locations automobiles")
    lecteur.add_argument("--profil", choices=PROFILS, default=os.environ.get("BFB_PROFIL", "defaut"),
                         help="« demo » : base jetable, jeu de données d'exemple et horloge réglable")
    lecteur.add_argument("--hote", default="127.0.0.1", help="adresse d'écoute (défaut : 127.0.0.1)")
    lecteur.add_argument("--port", type=int, default=8080, help="port d'écoute (défaut : 8080)")
    arguments = lecteur.parse_args()

    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)-7s %(name)s : %(message)s")
    application = creer_application(Parametres.pour_profil(arguments.profil))
    logging.getLogger("bfb_location").info(
        "Profil « %s » — documentation interactive : http://localhost:%d/docs", arguments.profil, arguments.port)
    uvicorn.run(application, host=arguments.hote, port=arguments.port)


if __name__ == "__main__":
    main()
