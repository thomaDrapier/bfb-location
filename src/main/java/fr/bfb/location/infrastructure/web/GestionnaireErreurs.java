package fr.bfb.location.infrastructure.web;

import fr.bfb.location.domain.commun.ConflitException;
import fr.bfb.location.domain.commun.DomaineException;
import fr.bfb.location.domain.commun.DonneeInvalideException;
import fr.bfb.location.domain.commun.IntrouvableException;
import fr.bfb.location.domain.commun.RegleMetierException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Traduit toutes les erreurs en réponses HTTP homogènes, au format standard
 * « Problem Details » (RFC 9457) :
 *
 * <pre>
 * {
 *   "title":  "Conflit",
 *   "status": 409,
 *   "detail": "Un véhicule immatriculé AB-123-CD existe déjà.",
 *   "code":   "IMMATRICULATION_DEJA_UTILISEE"
 * }
 * </pre>
 *
 * <p>C'est le seul endroit de l'application qui fait le lien entre une erreur métier et un
 * code de statut HTTP. Le domaine, lui, ignore tout de HTTP.</p>
 */
@RestControllerAdvice
public class GestionnaireErreurs extends ResponseEntityExceptionHandler {

    private static final Logger journal = LoggerFactory.getLogger(GestionnaireErreurs.class);

    /** 422 « Unprocessable Content » : requête comprise, mais refusée par une règle métier. */
    private static final HttpStatusCode REGLE_NON_RESPECTEE = HttpStatusCode.valueOf(422);

    // ------------------------------------------------------------------ erreurs métier

    /**
     * Les erreurs levées par le domaine et les cas d'usage.
     *
     * <p>{@link DomaineException} est une classe « scellée » : la liste de ses sous-classes est
     * fermée. Le compilateur vérifie donc que ce {@code switch} les traite toutes ; si l'on ajoute
     * un jour un nouveau type d'erreur métier, le projet ne compilera plus tant qu'on n'aura pas
     * décidé ici de son code HTTP.</p>
     */
    @ExceptionHandler(DomaineException.class)
    ProblemDetail erreurMetier(DomaineException erreur) {
        return switch (erreur) {
            case DonneeInvalideException e -> probleme(HttpStatus.BAD_REQUEST, "Donnée invalide", e.code(), e.getMessage());
            case IntrouvableException e -> probleme(HttpStatus.NOT_FOUND, "Ressource introuvable", e.code(), e.getMessage());
            case ConflitException e -> probleme(HttpStatus.CONFLICT, "Conflit", e.code(), e.getMessage());
            case RegleMetierException e -> probleme(REGLE_NON_RESPECTEE, "Règle métier non respectée", e.code(), e.getMessage());
        };
    }

    // ------------------------------------------------------------------ garde-fous de la base de données

    /**
     * Une contrainte de la base (unicité, clé étrangère) a refusé l'écriture. Cela n'arrive que si
     * deux demandes concurrentes ont passé en même temps les contrôles applicatifs : la base a tranché.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail contrainteViolee(DataIntegrityViolationException erreur) {
        journal.warn("Écriture refusée par une contrainte de la base : {}", erreur.getMostSpecificCause().getMessage());
        return probleme(HttpStatus.CONFLICT, "Conflit", "CONFLIT_DE_DONNEES",
                "L'opération entre en conflit avec des données existantes (doublon ou élément encore référencé).");
    }

    /** Deux opérations ont voulu modifier la même donnée au même moment : une seule a gagné. */
    @ExceptionHandler(ConcurrencyFailureException.class)
    ProblemDetail modificationConcurrente(ConcurrencyFailureException erreur) {
        journal.warn("Modification concurrente détectée : {}", erreur.getMessage());
        return probleme(HttpStatus.CONFLICT, "Conflit", "MODIFICATION_CONCURRENTE",
                "La donnée a été modifiée par une autre opération au même moment. Merci de réessayer.");
    }

    // ------------------------------------------------------------------ requêtes mal formées

    /** Le JSON reçu ne respecte pas les contraintes déclarées sur les objets « Request ». */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException erreur, HttpHeaders enTetes, HttpStatusCode statut, WebRequest requete) {
        List<ChampInvalide> champs = erreur.getBindingResult().getFieldErrors().stream()
                .map(champ -> new ChampInvalide(champ.getField(), champ.getDefaultMessage()))
                .toList();
        ProblemDetail probleme = probleme(HttpStatus.BAD_REQUEST, "Donnée invalide", "REQUETE_INVALIDE",
                "La requête contient " + champs.size() + " champ(s) invalide(s).");
        probleme.setProperty("champs", champs);
        return handleExceptionInternal(erreur, probleme, enTetes, statut, requete);
    }

    /** Le corps de la requête n'a pas pu être lu : JSON cassé, date impossible, valeur d'énumération inconnue… */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException erreur, HttpHeaders enTetes, HttpStatusCode statut, WebRequest requete) {
        ProblemDetail probleme = probleme(HttpStatus.BAD_REQUEST, "Donnée invalide", "REQUETE_ILLISIBLE",
                "Le corps de la requête est absent ou illisible : vérifiez le JSON, le format des dates "
                        + "(AAAA-MM-JJ), les identifiants et les valeurs des listes fermées.");
        return handleExceptionInternal(erreur, probleme, enTetes, statut, requete);
    }

    /** Un paramètre d'URL n'a pas le bon format (identifiant qui n'est pas un UUID, date ou état inconnus…). */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException erreur, HttpHeaders enTetes, HttpStatusCode statut, WebRequest requete) {
        String nom = erreur instanceof MethodArgumentTypeMismatchException e ? e.getName() : erreur.getPropertyName();
        ProblemDetail probleme = probleme(HttpStatus.BAD_REQUEST, "Donnée invalide", "PARAMETRE_INVALIDE",
                "Le paramètre « " + nom + " » a une valeur invalide : « " + erreur.getValue() + " ».");
        return handleExceptionInternal(erreur, probleme, enTetes, statut, requete);
    }

    /** Un paramètre d'URL obligatoire est absent. */
    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException erreur, HttpHeaders enTetes, HttpStatusCode statut,
            WebRequest requete) {
        ProblemDetail probleme = probleme(HttpStatus.BAD_REQUEST, "Donnée invalide", "PARAMETRE_MANQUANT",
                "Le paramètre « " + erreur.getParameterName() + " » est obligatoire.");
        return handleExceptionInternal(erreur, probleme, enTetes, statut, requete);
    }

    // ------------------------------------------------------------------ tout le reste

    /**
     * Filet de sécurité : une erreur que personne n'avait prévue. On l'écrit en détail dans le
     * journal du serveur, mais on ne renvoie au client qu'un message neutre (aucune fuite technique).
     */
    @ExceptionHandler(Exception.class)
    ProblemDetail erreurInattendue(Exception erreur) {
        journal.error("Erreur inattendue", erreur);
        return probleme(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur interne", "ERREUR_INTERNE",
                "Une erreur inattendue s'est produite. Elle a été enregistrée dans le journal du serveur.");
    }

    private static ProblemDetail probleme(HttpStatusCode statut, String titre, String code, String detail) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(statut, detail);
        probleme.setTitle(titre);
        probleme.setProperty("code", code);
        return probleme;
    }

    /** Un champ refusé par la validation, avec l'explication à afficher. */
    record ChampInvalide(String champ, String message) {
    }
}
