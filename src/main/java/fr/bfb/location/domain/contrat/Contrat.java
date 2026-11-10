package fr.bfb.location.domain.contrat;

import fr.bfb.location.domain.client.ClientId;
import fr.bfb.location.domain.commun.DonneeInvalideException;
import fr.bfb.location.domain.commun.RegleMetierException;
import fr.bfb.location.domain.commun.Texte;
import fr.bfb.location.domain.vehicule.VehiculeId;
import java.time.LocalDate;

/**
 * Un contrat de location : il lie un client et un véhicule sur une période (agrégat du domaine).
 *
 * <p>Le contrat ne contient pas les objets Client et Vehicule mais seulement leurs
 * <strong>identifiants</strong>. Chaque agrégat reste ainsi indépendant : on peut charger,
 * modifier et enregistrer un contrat sans toucher à la fiche du client.</p>
 *
 * <p>Comme pour le véhicule, l'état ne change que par des actions métier nommées, qui
 * s'appuient toutes sur la machine à états décrite dans {@link EtatContrat}.</p>
 */
public final class Contrat {

    private static final int LONGUEUR_MAX_MOTIF = 255;

    private final ContratId id;
    private final ClientId clientId;
    private final VehiculeId vehiculeId;
    private final Periode periode;
    private EtatContrat etat;
    /** Jour où le véhicule a réellement été rendu (vide tant que le contrat n'est pas terminé). */
    private LocalDate dateRetourEffective;
    /** Raison d'une annulation ou d'une fin anticipée (vide pour un contrat qui se déroule normalement). */
    private String motifCloture;

    private Contrat(ContratId id, ClientId clientId, VehiculeId vehiculeId, Periode periode, EtatContrat etat,
                    LocalDate dateRetourEffective, String motifCloture) {
        this.id = Texte.requis(id, "L'identifiant du contrat");
        this.clientId = Texte.requis(clientId, "Le client du contrat");
        this.vehiculeId = Texte.requis(vehiculeId, "Le véhicule du contrat");
        this.periode = Texte.requis(periode, "La période du contrat");
        this.etat = Texte.requis(etat, "L'état du contrat");
        this.dateRetourEffective = dateRetourEffective;
        this.motifCloture = motifCloture;
    }

    /**
     * Crée un nouveau contrat, toujours « en attente ».
     *
     * <p>Règle proposée : on ne crée pas de contrat dans le passé. Un contrat qui commence
     * aujourd'hui est accepté ; c'est le cas d'usage qui le démarrera aussitôt.</p>
     */
    public static Contrat creer(ClientId clientId, VehiculeId vehiculeId, Periode periode, LocalDate aujourdhui) {
        Texte.requis(periode, "La période du contrat");
        if (periode.debut().isBefore(aujourdhui)) {
            throw new DonneeInvalideException("CONTRAT_DANS_LE_PASSE",
                    "La date de début (" + periode.debut() + ") ne peut pas être antérieure à aujourd'hui ("
                            + aujourdhui + ").");
        }
        return new Contrat(ContratId.generer(), clientId, vehiculeId, periode, EtatContrat.EN_ATTENTE, null, null);
    }

    /** Reconstruit un contrat déjà enregistré (appelé par l'adaptateur de persistance). */
    public static Contrat reconstituer(ContratId id, ClientId clientId, VehiculeId vehiculeId, Periode periode,
                                       EtatContrat etat, LocalDate dateRetourEffective, String motifCloture) {
        return new Contrat(id, clientId, vehiculeId, periode, etat, dateRetourEffective, motifCloture);
    }

    // ------------------------------------------------------------------ actions métier

    /** La date de début est arrivée et le véhicule est remis au client. */
    public void demarrer() {
        passerA(EtatContrat.EN_COURS);
    }

    /** La date de fin est dépassée et le véhicule n'a pas été rendu. */
    public void marquerEnRetard() {
        passerA(EtatContrat.EN_RETARD);
    }

    /**
     * La location prend fin (véhicule rendu, ou immobilisé par une panne).
     *
     * @param dateRetour jour où le véhicule a réellement été récupéré
     * @param motif      explication en cas de fin inhabituelle, {@code null} pour un retour normal
     */
    public void terminer(LocalDate dateRetour, String motif) {
        Texte.requis(dateRetour, "La date de retour");
        passerA(EtatContrat.TERMINE);
        this.dateRetourEffective = dateRetour;
        this.motifCloture = nettoyerMotif(motif);
    }

    /** La location n'aura pas lieu. Seul un contrat encore « en attente » peut être annulé. */
    public void annuler(String motif) {
        passerA(EtatContrat.ANNULE);
        this.motifCloture = nettoyerMotif(motif);
    }

    private void passerA(EtatContrat cible) {
        if (!etat.peutPasserA(cible)) {
            throw new RegleMetierException("TRANSITION_CONTRAT_INTERDITE",
                    "Un contrat à l'état " + etat + " ne peut pas passer à l'état " + cible + ".");
        }
        this.etat = cible;
    }

    private static String nettoyerMotif(String motif) {
        if (motif == null || motif.isBlank()) {
            return null;
        }
        String propre = motif.strip();
        return propre.length() <= LONGUEUR_MAX_MOTIF ? propre : propre.substring(0, LONGUEUR_MAX_MOTIF);
    }

    // ------------------------------------------------------------------ questions posées au contrat

    /** Le contrat est en attente et sa date de début est arrivée (ou dépassée). */
    public boolean doitDemarrerAu(LocalDate jour) {
        return etat == EtatContrat.EN_ATTENTE && !jour.isBefore(periode.debut());
    }

    /** Le contrat est en cours alors que sa date de fin est dépassée : le client est en retard. */
    public boolean estEnRetardAu(LocalDate jour) {
        return etat == EtatContrat.EN_COURS && jour.isAfter(periode.fin());
    }

    /**
     * Ce contrat empêche-t-il de louer le même véhicule sur la période demandée ?
     *
     * <ul>
     *   <li>Un contrat terminé ou annulé ne bloque plus rien.</li>
     *   <li>Un contrat en attente ou en cours bloque sa propre période.</li>
     *   <li>Un contrat en retard bloque aussi jusqu'à aujourd'hui inclus : sa date de fin est
     *       dépassée mais le véhicule n'est toujours pas revenu.</li>
     * </ul>
     */
    public boolean occupeLeVehiculeSur(Periode demandee, LocalDate aujourdhui) {
        if (!etat.estActif()) {
            return false;
        }
        Periode occupee = periode;
        if (etat == EtatContrat.EN_RETARD && aujourdhui.isAfter(periode.fin())) {
            occupee = new Periode(periode.debut(), aujourdhui);
        }
        return occupee.chevauche(demandee);
    }

    // ------------------------------------------------------------------ lecture

    public ContratId id() {
        return id;
    }

    public ClientId clientId() {
        return clientId;
    }

    public VehiculeId vehiculeId() {
        return vehiculeId;
    }

    public Periode periode() {
        return periode;
    }

    public EtatContrat etat() {
        return etat;
    }

    public LocalDate dateRetourEffective() {
        return dateRetourEffective;
    }

    public String motifCloture() {
        return motifCloture;
    }

    /** Deux objets Contrat représentent le même contrat s'ils ont le même identifiant. */
    @Override
    public boolean equals(Object autre) {
        return autre instanceof Contrat contrat && id.equals(contrat.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "Contrat[" + id + ", " + periode + ", " + etat + "]";
    }
}
