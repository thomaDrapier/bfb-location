package fr.bfb.location.application.support;

import fr.bfb.location.application.port.sortie.ContratRepository;
import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.contrat.Contrat;
import fr.bfb.location.domain.contrat.ContratId;
import fr.bfb.location.domain.contrat.EtatContrat;
import fr.bfb.location.domain.contrat.FiltreContrats;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/** Faux référentiel de contrats, en mémoire, pour tester les cas d'usage sans base de données. */
public class ContratRepositoryEnMemoire implements ContratRepository {

    private final Map<ContratId, Contrat> contrats = new LinkedHashMap<>();

    @Override
    public Contrat enregistrer(Contrat contrat) {
        contrats.put(contrat.id(), copie(contrat));
        return contrat;
    }

    @Override
    public Optional<Contrat> trouverParId(ContratId id) {
        return Optional.ofNullable(contrats.get(id)).map(ContratRepositoryEnMemoire::copie);
    }

    @Override
    public List<Contrat> rechercher(FiltreContrats filtre) {
        return lister(filtre::accepte);
    }

    @Override
    public List<Contrat> listerParEtat(EtatContrat etat) {
        return lister(c -> c.etat() == etat);
    }

    @Override
    public List<Contrat> listerActifsDuVehicule(VehiculeId vehiculeId) {
        return lister(c -> c.etat().estActif() && c.vehiculeId().equals(vehiculeId));
    }

    @Override
    public List<Contrat> listerActifs() {
        return lister(c -> c.etat().estActif());
    }

    @Override
    public boolean existePourClient(ClientId clientId) {
        return contrats.values().stream().anyMatch(c -> c.clientId().equals(clientId));
    }

    @Override
    public boolean existePourVehicule(VehiculeId vehiculeId) {
        return contrats.values().stream().anyMatch(c -> c.vehiculeId().equals(vehiculeId));
    }

    private List<Contrat> lister(Predicate<Contrat> critere) {
        return contrats.values().stream()
                .filter(critere)
                .sorted(Comparator.comparing(c -> c.periode().debut()))
                .map(ContratRepositoryEnMemoire::copie)
                .toList();
    }

    private static Contrat copie(Contrat c) {
        return Contrat.reconstituer(c.id(), c.clientId(), c.vehiculeId(), c.periode(), c.etat(),
                c.dateRetourEffective(), c.motifCloture());
    }
}
