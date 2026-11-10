package fr.bfb.location.infrastructure.persistence;

import fr.bfb.location.domain.contrat.EtatContrat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Image d'un contrat telle qu'elle est rangée en base (table {@code contrat}).
 *
 * <p>Le client et le véhicule sont référencés par leur identifiant (colonnes {@code client_id}
 * et {@code vehicule_id}, protégées par des clés étrangères en base) plutôt que par des
 * associations JPA : on retrouve en base la même indépendance entre agrégats que dans le domaine.</p>
 */
@Entity
@Table(name = "contrat")
class ContratEntity {

    @Id
    UUID id;

    /** Numéro de version géré par JPA : détecte deux modifications simultanées de la même ligne. */
    @Version
    Long version;

    @Column(name = "client_id", nullable = false)
    UUID clientId;

    @Column(name = "vehicule_id", nullable = false)
    UUID vehiculeId;

    @Column(name = "date_debut", nullable = false)
    LocalDate dateDebut;

    @Column(name = "date_fin", nullable = false)
    LocalDate dateFin;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    EtatContrat etat;

    @Column(name = "date_retour_effective")
    LocalDate dateRetourEffective;

    @Column(name = "motif_cloture")
    String motifCloture;

    /** Constructeur sans argument exigé par JPA. */
    protected ContratEntity() {
    }
}
