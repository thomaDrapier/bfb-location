package fr.bfb.location.application.support;

import fr.bfb.location.application.port.sortie.VehiculeRepository;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Immatriculation;
import fr.bfb.location.domain.vehicule.Vehicule;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Faux référentiel de véhicules, en mémoire, pour tester les cas d'usage sans base de données. */
public class VehiculeRepositoryEnMemoire implements VehiculeRepository {

    private final Map<VehiculeId, Vehicule> vehicules = new LinkedHashMap<>();

    @Override
    public Vehicule enregistrer(Vehicule vehicule) {
        vehicules.put(vehicule.id(), copie(vehicule));
        return vehicule;
    }

    @Override
    public Optional<Vehicule> trouverParId(VehiculeId id) {
        return Optional.ofNullable(vehicules.get(id)).map(VehiculeRepositoryEnMemoire::copie);
    }

    /** En mémoire et sur un seul fil d'exécution, il n'y a rien à verrouiller. */
    @Override
    public Optional<Vehicule> trouverParIdAvecVerrou(VehiculeId id) {
        return trouverParId(id);
    }

    @Override
    public Optional<Vehicule> trouverParImmatriculation(Immatriculation immatriculation) {
        return vehicules.values().stream()
                .filter(v -> v.immatriculation().equals(immatriculation))
                .findFirst()
                .map(VehiculeRepositoryEnMemoire::copie);
    }

    @Override
    public List<Vehicule> listerTous() {
        return vehicules.values().stream().map(VehiculeRepositoryEnMemoire::copie).toList();
    }

    @Override
    public List<Vehicule> listerParEtat(EtatVehicule etat) {
        return vehicules.values().stream()
                .filter(v -> v.etat() == etat)
                .map(VehiculeRepositoryEnMemoire::copie)
                .toList();
    }

    @Override
    public void supprimer(VehiculeId id) {
        vehicules.remove(id);
    }

    private static Vehicule copie(Vehicule v) {
        return Vehicule.reconstituer(v.id(), v.marque(), v.modele(), v.motorisation(), v.couleur(),
                v.immatriculation(), v.dateAcquisition(), v.etat());
    }
}
