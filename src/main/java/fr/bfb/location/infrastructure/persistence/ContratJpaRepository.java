package fr.bfb.location.infrastructure.persistence;

import fr.bfb.location.domain.contrat.EtatContrat;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Accès à la table {@code contrat} fourni par Spring Data JPA.
 * {@link JpaSpecificationExecutor} permet en plus les recherches à critères facultatifs.
 */
interface ContratJpaRepository extends JpaRepository<ContratEntity, UUID>, JpaSpecificationExecutor<ContratEntity> {

    List<ContratEntity> findByEtatOrderByDateDebutAsc(EtatContrat etat);

    List<ContratEntity> findByEtatInOrderByDateDebutAsc(Collection<EtatContrat> etats);

    List<ContratEntity> findByVehiculeIdAndEtatInOrderByDateDebutAsc(UUID vehiculeId, Collection<EtatContrat> etats);

    boolean existsByClientId(UUID clientId);

    boolean existsByVehiculeId(UUID vehiculeId);
}
