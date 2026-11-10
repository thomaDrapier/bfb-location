package fr.bfb.location.infrastructure.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Accès à la table {@code client} fourni par Spring Data JPA.
 * Il n'y a aucune implémentation à écrire : Spring fabrique les requêtes SQL à partir du nom des méthodes.
 */
interface ClientJpaRepository extends JpaRepository<ClientEntity, UUID> {

    Optional<ClientEntity> findByNomNormaliseAndPrenomNormaliseAndDateNaissance(
            String nomNormalise, String prenomNormalise, LocalDate dateNaissance);

    Optional<ClientEntity> findByNumeroPermis(String numeroPermis);

    List<ClientEntity> findAllByOrderByNomNormaliseAscPrenomNormaliseAsc();
}
