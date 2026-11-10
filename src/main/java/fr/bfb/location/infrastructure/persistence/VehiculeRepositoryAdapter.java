package fr.bfb.location.infrastructure.persistence;

import fr.bfb.location.application.port.sortie.VehiculeRepository;
import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Immatriculation;
import fr.bfb.location.domain.vehicule.Vehicule;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Adaptateur de sortie : réalise le port {@link VehiculeRepository} avec JPA et une base SQL. */
@Repository
class VehiculeRepositoryAdapter implements VehiculeRepository {

    private final VehiculeJpaRepository jpa;

    VehiculeRepositoryAdapter(VehiculeJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Vehicule enregistrer(Vehicule vehicule) {
        VehiculeEntity ligne = jpa.findById(vehicule.id().valeur()).orElseGet(VehiculeEntity::new);
        ligne.id = vehicule.id().valeur();
        ligne.marque = vehicule.marque();
        ligne.modele = vehicule.modele();
        ligne.motorisation = vehicule.motorisation();
        ligne.couleur = vehicule.couleur();
        ligne.immatriculation = vehicule.immatriculation().valeur();
        ligne.dateAcquisition = vehicule.dateAcquisition();
        ligne.etat = vehicule.etat();
        jpa.save(ligne);
        return vehicule;
    }

    @Override
    public Optional<Vehicule> trouverParId(VehiculeId id) {
        return jpa.findById(id.valeur()).map(VehiculeRepositoryAdapter::versDomaine);
    }

    @Override
    public Optional<Vehicule> trouverParIdAvecVerrou(VehiculeId id) {
        return jpa.findByIdAvecVerrou(id.valeur()).map(VehiculeRepositoryAdapter::versDomaine);
    }

    @Override
    public Optional<Vehicule> trouverParImmatriculation(Immatriculation immatriculation) {
        return jpa.findByImmatriculation(immatriculation.valeur()).map(VehiculeRepositoryAdapter::versDomaine);
    }

    @Override
    public List<Vehicule> listerTous() {
        return jpa.findAllByOrderByImmatriculationAsc().stream().map(VehiculeRepositoryAdapter::versDomaine).toList();
    }

    @Override
    public List<Vehicule> listerParEtat(EtatVehicule etat) {
        return jpa.findByEtatOrderByImmatriculationAsc(etat).stream()
                .map(VehiculeRepositoryAdapter::versDomaine)
                .toList();
    }

    @Override
    public void supprimer(VehiculeId id) {
        jpa.deleteById(id.valeur());
    }

    private static Vehicule versDomaine(VehiculeEntity ligne) {
        return Vehicule.reconstituer(
                new VehiculeId(ligne.id),
                ligne.marque,
                ligne.modele,
                ligne.motorisation,
                ligne.couleur,
                new Immatriculation(ligne.immatriculation),
                ligne.dateAcquisition,
                ligne.etat);
    }
}
