package fr.bfb.location.infrastructure.persistence;

import fr.bfb.location.domain.vehicule.EtatVehicule;
import fr.bfb.location.domain.vehicule.Motorisation;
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

/** Image d'un véhicule telle qu'elle est rangée en base (table {@code vehicule}). */
@Entity
@Table(name = "vehicule")
class VehiculeEntity {

    @Id
    UUID id;

    /** Numéro de version géré par JPA : détecte deux modifications simultanées de la même ligne. */
    @Version
    Long version;

    @Column(nullable = false)
    String marque;

    @Column(nullable = false)
    String modele;

    /** Les énumérations sont stockées en toutes lettres : la base reste lisible et l'ordre des valeurs peut changer. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    Motorisation motorisation;

    @Column(nullable = false)
    String couleur;

    @Column(nullable = false)
    String immatriculation;

    @Column(name = "date_acquisition", nullable = false)
    LocalDate dateAcquisition;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false)
    EtatVehicule etat;

    /** Constructeur sans argument exigé par JPA. */
    protected VehiculeEntity() {
    }
}
