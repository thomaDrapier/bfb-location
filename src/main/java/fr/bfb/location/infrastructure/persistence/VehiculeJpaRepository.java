package fr.bfb.location.infrastructure.persistence;

import fr.bfb.location.domain.vehicule.EtatVehicule;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Accès à la table {@code vehicule} fourni par Spring Data JPA. */
interface VehiculeJpaRepository extends JpaRepository<VehiculeEntity, UUID> {

    Optional<VehiculeEntity> findByImmatriculation(String immatriculation);

    List<VehiculeEntity> findByEtatOrderByImmatriculationAsc(EtatVehicule etat);

    List<VehiculeEntity> findAllByOrderByImmatriculationAsc();

    /**
     * Lit le véhicule en posant un verrou d'écriture sur sa ligne ({@code SELECT … FOR UPDATE}).
     * Une autre transaction qui demande le même verrou attend que la première soit terminée.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VehiculeEntity v where v.id = :id")
    Optional<VehiculeEntity> findByIdAvecVerrou(@Param("id") UUID id);
}
