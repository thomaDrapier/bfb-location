package fr.bfb.location.infrastructure.persistence;

import fr.bfb.location.application.port.sortie.ContratRepository;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.ContratId;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.contrat.FiltreContrats;
import fr.bfb.location.domain.contrat.Periode;
import fr.bfb.location.domain.vehicule.VehiculeId;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

/** Adaptateur de sortie : réalise le port {@link ContratRepository} avec JPA et une base SQL. */
@Repository
class ContratRepositoryAdapter implements ContratRepository {

    /** Les états « actifs » sont définis par le domaine ; on ne recopie pas la liste ici. */
    private static final List<EtatContrat> ETATS_ACTIFS =
            Arrays.stream(EtatContrat.values()).filter(EtatContrat::estActif).toList();

    private final ContratJpaRepository jpa;

    ContratRepositoryAdapter(ContratJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Contrat enregistrer(Contrat contrat) {
        ContratEntity ligne = jpa.findById(contrat.id().valeur()).orElseGet(ContratEntity::new);
        ligne.id = contrat.id().valeur();
        ligne.clientId = contrat.clientId().valeur();
        ligne.vehiculeId = contrat.vehiculeId().valeur();
        ligne.dateDebut = contrat.periode().debut();
        ligne.dateFin = contrat.periode().fin();
        ligne.etat = contrat.etat();
        ligne.dateRetourEffective = contrat.dateRetourEffective();
        ligne.motifCloture = contrat.motifCloture();
        jpa.save(ligne);
        return contrat;
    }

    @Override
    public Optional<Contrat> trouverParId(ContratId id) {
        return jpa.findById(id.valeur()).map(ContratRepositoryAdapter::versDomaine);
    }

    /** Construit la requête à la volée : seuls les critères renseignés donnent lieu à une condition SQL. */
    @Override
    public List<Contrat> rechercher(FiltreContrats filtre) {
        Specification<ContratEntity> criteres = (contrat, requete, sql) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (filtre.etat() != null) {
                conditions.add(sql.equal(contrat.get("etat"), filtre.etat()));
            }
            if (filtre.clientId() != null) {
                conditions.add(sql.equal(contrat.get("clientId"), filtre.clientId().valeur()));
            }
            if (filtre.vehiculeId() != null) {
                conditions.add(sql.equal(contrat.get("vehiculeId"), filtre.vehiculeId().valeur()));
            }
            return sql.and(conditions.toArray(Predicate[]::new));
        };
        return jpa.findAll(criteres, Sort.by("dateDebut")).stream().map(ContratRepositoryAdapter::versDomaine).toList();
    }

    @Override
    public List<Contrat> listerParEtat(EtatContrat etat) {
        return jpa.findByEtatOrderByDateDebutAsc(etat).stream().map(ContratRepositoryAdapter::versDomaine).toList();
    }

    @Override
    public List<Contrat> listerActifsDuVehicule(VehiculeId vehiculeId) {
        return jpa.findByVehiculeIdAndEtatInOrderByDateDebutAsc(vehiculeId.valeur(), ETATS_ACTIFS).stream()
                .map(ContratRepositoryAdapter::versDomaine)
                .toList();
    }

    @Override
    public List<Contrat> listerActifs() {
        return jpa.findByEtatInOrderByDateDebutAsc(ETATS_ACTIFS).stream()
                .map(ContratRepositoryAdapter::versDomaine)
                .toList();
    }

    @Override
    public boolean existePourClient(ClientId clientId) {
        return jpa.existsByClientId(clientId.valeur());
    }

    @Override
    public boolean existePourVehicule(VehiculeId vehiculeId) {
        return jpa.existsByVehiculeId(vehiculeId.valeur());
    }

    private static Contrat versDomaine(ContratEntity ligne) {
        return Contrat.reconstituer(
                new ContratId(ligne.id),
                new ClientId(ligne.clientId),
                new VehiculeId(ligne.vehiculeId),
                new Periode(ligne.dateDebut, ligne.dateFin),
                ligne.etat,
                ligne.dateRetourEffective,
                ligne.motifCloture);
    }
}
