"""Les objets JSON échangés par l'API : ce qu'elle reçoit (``…Request``) et ce qu'elle renvoie (``…Response``).

On n'expose jamais directement les objets du domaine : le format de l'API est un contrat passé
avec les appelants, il doit pouvoir rester stable même si le modèle interne évolue.

Les contrôles déclarés ici servent au confort de l'appelant : en cas de saisie incomplète, il
reçoit d'un coup la liste de *tous* les champs en erreur. Les règles métier, elles, restent
garanties par le domaine, que l'on passe par l'API ou non.
"""

from __future__ import annotations

import datetime as dt
from datetime import date
from typing import Annotated, Any
from uuid import UUID

from pydantic import AfterValidator, BaseModel, ConfigDict, Field
from pydantic.alias_generators import to_camel
from pydantic_core import PydanticCustomError

from bfb_location.application.ports.entree import (
    DemandeDeLocation,
    DonneesClient,
    DonneesVehicule,
    Rapport,
    ResultatPanne,
)
from bfb_location.domain.client import Adresse, Client, ClientId
from bfb_location.domain.contrat import Contrat, EtatContrat
from bfb_location.domain.vehicule import EtatVehicule, Motorisation, Vehicule, VehiculeId

ERREURS_DE_SAISIE = frozenset({"obligatoire", "trop_long"})
"""Erreurs de validation propres à l'API (champ vide, texte trop long). Toute autre erreur
signale un corps de requête illisible (JSON cassé, date ou valeur inconnue…)."""


# ---------------------------------------------------------------------------------------- outils de validation

def obligatoire(message: str) -> AfterValidator:
    """Le champ doit être présent et non vide ; sinon ``message`` est renvoyé à l'appelant."""
    def verifier(valeur: Any) -> Any:
        if valeur is None or (isinstance(valeur, str) and not valeur.strip()):
            raise PydanticCustomError("obligatoire", message)
        return valeur

    verifier.obligatoire = True  # type: ignore[attr-defined]
    return AfterValidator(verifier)


def au_plus(maximum: int, message: str) -> AfterValidator:
    """Le texte ne doit pas dépasser ``maximum`` caractères."""
    def verifier(valeur: Any) -> Any:
        if isinstance(valeur, str) and len(valeur) > maximum:
            raise PydanticCustomError("trop_long", message)
        return valeur

    return AfterValidator(verifier)


def _champs_obligatoires(schema: dict[str, Any], modele: type[BaseModel]) -> None:
    """Indique dans la documentation (OpenAPI) quels champs sont obligatoires.

    Les champs ont une valeur par défaut ``None`` pour que leur absence produise le même message
    clair qu'un champ vide (« Le nom est obligatoire. ») plutôt que le message générique de pydantic.
    """
    schema["required"] = [
        champ.alias or nom for nom, champ in modele.model_fields.items()
        if any(getattr(getattr(m, "func", None), "obligatoire", False) for m in champ.metadata)]


def facultatif(exemple: Any = None, description: str | None = None) -> Any:
    """Valeur par défaut d'un champ : ``None``, toujours soumis aux contrôles (``obligatoire``…)."""
    return Field(default=None, validate_default=True, description=description,
                 examples=[exemple] if exemple is not None else None)


class ModeleRequete(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, validate_by_name=True, validate_by_alias=True,
                              json_schema_extra=_champs_obligatoires)


class ModeleReponse(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, validate_by_name=True, validate_by_alias=True)


# ---------------------------------------------------------------------------------------- clients

class AdresseDto(ModeleRequete):
    """Adresse postale, en entrée comme en sortie de l'API."""

    rue: Annotated[str | None, obligatoire("La rue est obligatoire."),
                   au_plus(255, "La rue ne doit pas dépasser 255 caractères.")] = facultatif("12 rue de la Paix")
    code_postal: Annotated[str | None, obligatoire("Le code postal est obligatoire."),
                           au_plus(10, "Le code postal ne doit pas dépasser 10 caractères.")] = facultatif("75002")
    ville: Annotated[str | None, obligatoire("La ville est obligatoire."),
                     au_plus(100, "La ville ne doit pas dépasser 100 caractères.")] = facultatif("Paris")
    pays: Annotated[str | None, au_plus(100, "Le pays ne doit pas dépasser 100 caractères.")] = facultatif(
        "France", "Facultatif : « France » par défaut.")

    @classmethod
    def depuis(cls, adresse: Adresse) -> AdresseDto:
        return cls(rue=adresse.rue, code_postal=adresse.code_postal, ville=adresse.ville, pays=adresse.pays)


class ClientRequest(ModeleRequete):
    """Corps JSON attendu pour créer ou modifier un client."""

    nom: Annotated[str | None, obligatoire("Le nom est obligatoire."),
                   au_plus(100, "Le nom ne doit pas dépasser 100 caractères.")] = facultatif("Dupont")
    prenom: Annotated[str | None, obligatoire("Le prénom est obligatoire."),
                      au_plus(100, "Le prénom ne doit pas dépasser 100 caractères.")] = facultatif("Marie")
    date_naissance: Annotated[date | None, obligatoire("La date de naissance est obligatoire.")] = facultatif(
        "1990-04-12")
    numero_permis: Annotated[str | None, obligatoire("Le numéro de permis est obligatoire.")] = facultatif(
        "12AB34567")
    adresse: Annotated[AdresseDto | None, obligatoire("L'adresse est obligatoire.")] = facultatif()

    def vers_donnees(self) -> DonneesClient:
        """Traduit le JSON reçu en données d'entrée du cas d'usage."""
        adresse = self.adresse or AdresseDto()
        return DonneesClient(self.nom, self.prenom, self.date_naissance, self.numero_permis,
                             adresse.rue, adresse.code_postal, adresse.ville, adresse.pays)


class ClientResponse(ModeleReponse):
    """Représentation JSON d'un client renvoyée par l'API."""

    id: UUID
    nom: str
    prenom: str
    date_naissance: date
    numero_permis: str
    adresse: AdresseDto

    @classmethod
    def depuis(cls, client: Client) -> ClientResponse:
        return cls(id=client.id.valeur, nom=client.nom, prenom=client.prenom, date_naissance=client.date_naissance,
                   numero_permis=client.numero_permis.valeur, adresse=AdresseDto.depuis(client.adresse))


# ---------------------------------------------------------------------------------------- véhicules

class VehiculeRequest(ModeleRequete):
    """Corps JSON attendu pour créer ou modifier un véhicule.
    L'état n'y figure pas : il ne change que par les actions « panne » et « remise en service », et par les contrats."""

    marque: Annotated[str | None, obligatoire("La marque est obligatoire."),
                      au_plus(100, "La marque ne doit pas dépasser 100 caractères.")] = facultatif("Renault")
    modele: Annotated[str | None, obligatoire("Le modèle est obligatoire."),
                      au_plus(100, "Le modèle ne doit pas dépasser 100 caractères.")] = facultatif("Clio")
    motorisation: Annotated[Motorisation | None, obligatoire("La motorisation est obligatoire.")] = facultatif(
        "ESSENCE")
    couleur: Annotated[str | None, obligatoire("La couleur est obligatoire."),
                       au_plus(50, "La couleur ne doit pas dépasser 50 caractères.")] = facultatif("Bleu")
    immatriculation: Annotated[str | None, obligatoire("Le numéro d'immatriculation est obligatoire.")] = facultatif(
        "AB-123-CD")
    date_acquisition: Annotated[date | None, obligatoire("La date d'acquisition est obligatoire.")] = facultatif(
        "2023-06-15")

    def vers_donnees(self) -> DonneesVehicule:
        """Traduit le JSON reçu en données d'entrée du cas d'usage."""
        return DonneesVehicule(self.marque, self.modele, self.motorisation, self.couleur, self.immatriculation,
                               self.date_acquisition)


class VehiculeResponse(ModeleReponse):
    """Représentation JSON d'un véhicule renvoyée par l'API."""

    id: UUID
    marque: str
    modele: str
    motorisation: Motorisation
    couleur: str
    immatriculation: str
    date_acquisition: date
    etat: EtatVehicule

    @classmethod
    def depuis(cls, vehicule: Vehicule) -> VehiculeResponse:
        return cls(id=vehicule.id.valeur, marque=vehicule.marque, modele=vehicule.modele,
                   motorisation=vehicule.motorisation, couleur=vehicule.couleur,
                   immatriculation=vehicule.immatriculation.valeur, date_acquisition=vehicule.date_acquisition,
                   etat=vehicule.etat)


# ---------------------------------------------------------------------------------------- contrats

class ContratRequest(ModeleRequete):
    """Corps JSON attendu pour créer un contrat de location."""

    client_id: Annotated[UUID | None, obligatoire("L'identifiant du client est obligatoire.")] = facultatif()
    vehicule_id: Annotated[UUID | None, obligatoire("L'identifiant du véhicule est obligatoire.")] = facultatif()
    date_debut: Annotated[date | None, obligatoire("La date de début est obligatoire.")] = facultatif(
        "2026-12-01", "Premier jour de location (inclus).")
    date_fin: Annotated[date | None, obligatoire("La date de fin est obligatoire.")] = facultatif(
        "2026-12-05", "Dernier jour de location (inclus) : le véhicule doit être rendu ce jour-là au plus tard.")

    def vers_demande(self) -> DemandeDeLocation:
        """Traduit le JSON reçu en demande pour le cas d'usage."""
        return DemandeDeLocation(ClientId(self.client_id) if self.client_id else None,
                                 VehiculeId(self.vehicule_id) if self.vehicule_id else None,
                                 self.date_debut, self.date_fin)


class AnnulationRequest(ModeleRequete):
    """Corps JSON (facultatif) d'une demande d'annulation de contrat."""

    motif: Annotated[str | None, au_plus(255, "Le motif ne doit pas dépasser 255 caractères.")] = facultatif(
        "Le client a changé ses dates de vacances")


class ContratResponse(ModeleReponse):
    """Représentation JSON d'un contrat renvoyée par l'API.
    Les champs vides (``dateRetourEffective``, ``motifCloture``) ne sont pas écrits dans le JSON."""

    id: UUID
    client_id: UUID
    vehicule_id: UUID
    date_debut: date
    date_fin: date
    etat: EtatContrat
    date_retour_effective: date | None = None
    motif_cloture: str | None = None

    @classmethod
    def depuis(cls, contrat: Contrat) -> ContratResponse:
        return cls(id=contrat.id.valeur, client_id=contrat.client_id.valeur, vehicule_id=contrat.vehicule_id.valeur,
                   date_debut=contrat.periode.debut, date_fin=contrat.periode.fin, etat=contrat.etat,
                   date_retour_effective=contrat.date_retour_effective, motif_cloture=contrat.motif_cloture)

    @classmethod
    def depuis_liste(cls, contrats: list[Contrat]) -> list[ContratResponse]:
        return [cls.depuis(contrat) for contrat in contrats]


class DeclarationPanneResponse(ModeleReponse):
    """Réponse à une déclaration de panne : le véhicule mis à jour et les contrats que la panne a touchés."""

    vehicule: VehiculeResponse
    contrats_annules: list[ContratResponse]
    contrats_interrompus: list[ContratResponse]

    @classmethod
    def depuis(cls, resultat: ResultatPanne) -> DeclarationPanneResponse:
        return cls(vehicule=VehiculeResponse.depuis(resultat.vehicule),
                   contrats_annules=ContratResponse.depuis_liste(resultat.contrats_annules),
                   contrats_interrompus=ContratResponse.depuis_liste(resultat.contrats_interrompus))


class RapportActualisationResponse(ModeleReponse):
    """Compte rendu du traitement « le temps qui passe » : ce qui a changé, à quelle date."""

    date: dt.date
    contrats_demarres: list[ContratResponse]
    contrats_passes_en_retard: list[ContratResponse]
    contrats_annules: list[ContratResponse]

    @classmethod
    def depuis(cls, rapport: Rapport) -> RapportActualisationResponse:
        return cls(date=rapport.date,
                   contrats_demarres=ContratResponse.depuis_liste(rapport.demarres),
                   contrats_passes_en_retard=ContratResponse.depuis_liste(rapport.passes_en_retard),
                   contrats_annules=ContratResponse.depuis_liste(rapport.annules))

