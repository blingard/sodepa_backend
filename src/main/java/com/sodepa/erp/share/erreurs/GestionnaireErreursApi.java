package com.sodepa.erp.share.erreurs;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Traduit les exceptions en réponses HTTP exploitables.
 *
 * <p>
 * Sans ce gestionnaire, le projet renvoyait <strong>500 pour tout</strong> :
 * mot de passe erroné, en-tête de corrélation absent, habilitation manquante,
 * nom d'utilisateur déjà pris. Le client ne pouvait ni informer correctement
 * l'utilisateur, ni décider quoi faire — un refus de droits et une panne
 * serveur se ressemblaient trait pour trait.
 * </p>
 *
 * <p>
 * Le corps suit la forme que le front sait déjà lire :
 * {@code {status, code, message, errors?, details?, path, timestamp}}. {@code errors}
 * n'apparaît que pour les erreurs de validation, indexé par nom de champ, ce
 * qui permet de les replacer dans le formulaire au lieu d'une bulle globale.
 * {@code details} porte les valeurs d'un refus métier (le disponible restant
 * d'une ligne, par exemple), quand l'exception en fournit.
 * </p>
 *
 * <p>
 * <strong>Aucune trace d'exécution n'est exposée.</strong> Elle part au journal
 * serveur ; la renvoyer au client livrerait la structure interne de
 * l'application à qui sait provoquer une erreur.
 * </p>
 */
@Slf4j
@RestControllerAdvice
public class GestionnaireErreursApi {

    /** Erreurs applicatives, qui portent déjà leur statut. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> traiterApi(ApiException ex, HttpServletRequest requete) {
        // `warn` et non `error` : ce sont des refus attendus, pas des pannes.
        log.warn("{} sur {} : {}", ex.getCode(), requete.getRequestURI(), ex.getMessage());
        ResponseEntity<Map<String, Object>> reponse = reponse(ex.getStatus(), ex.getCode(), ex.getMessage(), null, requete);
        if (!ex.getDetails().isEmpty() && reponse.getBody() != null) {
            reponse.getBody().put("details", ex.getDetails());
        }
        return reponse;
    }

    /** Refus émis par Spring Security lui-même. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> traiterAccesRefuse(
            AccessDeniedException ex, HttpServletRequest requete) {
        log.warn("Accès refusé sur {} : {}", requete.getRequestURI(), ex.getMessage());
        return reponse(HttpStatus.FORBIDDEN, "ACCES_REFUSE",
                "Vous n'avez pas les droits nécessaires pour cette opération.", null, requete);
    }

    /**
     * Violations de contraintes sur le corps de la requête.
     *
     * <p>Renvoyées champ par champ : c'est ce qui permet au formulaire
     * d'afficher chaque message sous le bon libellé.</p>
     */
    /** Violations de contraintes sur les paramètres de méthode (Spring 6+). */
    @ExceptionHandler(org.springframework.web.method.annotation.HandlerMethodValidationException.class)
    public ResponseEntity<Map<String, Object>> traiterHandlerMethodValidation(
            org.springframework.web.method.annotation.HandlerMethodValidationException ex, HttpServletRequest requete) {
        Map<String, String> champs = new TreeMap<>();
        ex.getParameterValidationResults().forEach(result -> {
            String paramName = result.getMethodParameter().getParameterName();
            result.getResolvableErrors().forEach(err -> {
                champs.put(paramName != null ? paramName : "parametre",
                        err.getDefaultMessage() == null ? "Valeur invalide." : err.getDefaultMessage());
            });
        });
        return reponse(HttpStatus.BAD_REQUEST, "VALIDATION",
                "Certains paramètres sont invalides.", champs, requete);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> traiterValidation(
            MethodArgumentNotValidException ex, HttpServletRequest requete) {
        Map<String, String> champs = new TreeMap<>();
        ex.getBindingResult().getFieldErrors().forEach(erreur -> champs.put(
                erreur.getField(),
                erreur.getDefaultMessage() == null ? "Valeur invalide." : erreur.getDefaultMessage()));
        return reponse(HttpStatus.BAD_REQUEST, "VALIDATION",
                "Certains champs sont invalides.", champs, requete);
    }

    /**
     * Corps JSON illisible ou mal formé (message neutralisé sans fuite Jackson).
     *
     * <p>Quand Jackson désigne le champ fautif (valeur absente ou nulle pour un
     * oui/non ou un nombre, valeur d'un mauvais type), la réponse le place sous
     * {@code details.constats}, comme un refus de création : le formulaire
     * l'affiche sous le bon champ. Son code de premier niveau est celui du
     * constat ({@code CHAMP_OBLIGATOIRE} ou {@code CHAMP_TYPE_INVALIDE}) ;
     * un JSON illisible garde {@code REQUETE_INVALIDE}.</p>
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> traiterJsonIllisible(
            HttpMessageNotReadableException ex, HttpServletRequest requete) {
        log.warn("Corps JSON invalide sur {} : {}", requete.getRequestURI(), ex.getMessage());
        Optional<Map<String, Object>> constat = ConstatsCorpsJson.constat(ex);
        if (constat.isEmpty()) {
            return reponse(HttpStatus.BAD_REQUEST, "REQUETE_INVALIDE",
                    "Le format du corps JSON ou des paramètres fournis est invalide.", null, requete);
        }
        ResponseEntity<Map<String, Object>> reponse = reponse(HttpStatus.BAD_REQUEST,
                (String) constat.get().get("code"), (String) constat.get().get("message"), null, requete);
        if (reponse.getBody() != null) {
            reponse.getBody().put("details", Map.of("constats", List.of(constat.get())));
        }
        return reponse;
    }

    /** Paramètre d'URL ou de requête dont le type ne correspond pas (message neutralisé sans nom de classe Java). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> traiterTypeInvalide(
            MethodArgumentTypeMismatchException ex, HttpServletRequest requete) {
        log.warn("Type de paramètre invalide sur {} ({}) : {}", requete.getRequestURI(), ex.getName(), ex.getMessage());
        String param = ex.getName() != null ? ex.getName() : "paramètre";
        return reponse(HttpStatus.BAD_REQUEST, "REQUETE_INVALIDE",
                "Le format du paramètre '" + param + "' est invalide.", null, requete);
    }

    /** Argument métier invalide : le message vient du code de l'application. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> traiterRequeteInvalide(
            IllegalArgumentException ex, HttpServletRequest requete) {
        log.warn("Requête invalide sur {} : {}", requete.getRequestURI(), ex.getMessage());
        return reponse(HttpStatus.BAD_REQUEST, "REQUETE_INVALIDE", ex.getMessage(), null, requete);
    }

    /** Conflits de concurrence optimiste (@Version), contraintes DB ou états métier incompatibles. */
    @ExceptionHandler({
            OptimisticLockingFailureException.class,
            DataIntegrityViolationException.class
    })
    public ResponseEntity<Map<String, Object>> traiterConflitDonnees(
            Exception ex, HttpServletRequest requete) {
        log.warn("Conflit de persistance/concurrence sur {} : {}", requete.getRequestURI(), ex.getMessage());
        String msg = ex instanceof OptimisticLockingFailureException
                ? "Conflit de modification concurrente : la ressource a été modifiée par un autre utilisateur. Veuillez rafraîchir."
                : "Conflit d'intégrité des données (doublon ou référence invalide).";
        return reponse(HttpStatus.CONFLICT, "CONFLIT_DONNEES", msg, null, requete);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> traiterEtatInvalide(
            IllegalStateException ex, HttpServletRequest requete) {
        log.warn("État métier incompatible sur {} : {}", requete.getRequestURI(), ex.getMessage());
        return reponse(HttpStatus.CONFLICT, "ETAT_INVALIDE", ex.getMessage(), null, requete);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> traiterFichierTropVolumineux(
            MaxUploadSizeExceededException ex, HttpServletRequest requete) {
        if (nomTropLong(ex)) {
            return reponse(HttpStatus.BAD_REQUEST, "NOM_FICHIER_TROP_LONG",
                    "Le nom du fichier est trop long : renommez-le, puis joignez-le de nouveau.", null, requete);
        }
        log.warn("Fichier trop volumineux sur {} : {}", requete.getRequestURI(), ex.getMessage());
        return reponse(HttpStatus.PAYLOAD_TOO_LARGE, "FICHIER_TROP_VOLUMINEUX",
                "La taille du fichier dépasse la limite maximale autorisée.", null, requete);
    }

    /** Tomcat range aussi sous « trop volumineux » un en-tête de fichier trop long ; seul son nom peut l'allonger. */
    private static boolean nomTropLong(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (String.valueOf(cause.getMessage()).toLowerCase(java.util.Locale.ROOT).contains("header")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Route que l'API ne sert pas.
     *
     * <p>Sans ce traitement, l'exception tombait dans le filet de sécurité : une
     * faute de frappe dans une URL, ou un front en avance sur son serveur,
     * rendait un 500 et remplissait le journal d'erreurs de fausses pannes.</p>
     */
    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<Map<String, Object>> traiterRouteInconnue(Exception ex, HttpServletRequest requete) {
        log.warn("Route inconnue : {} {}", requete.getMethod(), requete.getRequestURI());
        return reponse(HttpStatus.NOT_FOUND, "ROUTE_INCONNUE", "Cette adresse n'existe pas.", null, requete);
    }

    /** Route connue, appelée avec une autre méthode HTTP ; {@code Allow} dit celles qu'elle accepte. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> traiterMethodeRefusee(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest requete) {
        log.warn("Méthode {} refusée sur {}", ex.getMethod(), requete.getRequestURI());
        ResponseEntity<Map<String, Object>> reponse = reponse(HttpStatus.METHOD_NOT_ALLOWED, "METHODE_NON_AUTORISEE",
                "Cette adresse n'accepte pas la méthode " + ex.getMethod() + ".", null, requete);
        return ResponseEntity.status(reponse.getStatusCode()).headers(ex.getHeaders()).body(reponse.getBody());
    }

    /** Corps envoyé dans un format que la route ne lit pas. */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> traiterFormatRefuse(
            HttpMediaTypeNotSupportedException ex, HttpServletRequest requete) {
        log.warn("Format {} refusé sur {}", ex.getContentType(), requete.getRequestURI());
        return reponse(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "FORMAT_NON_PRIS_EN_CHARGE",
                "Le format du contenu envoyé n'est pas pris en charge par cette adresse.", null, requete);
    }

    /** Paramètre, pièce ou en-tête absents : c'est la requête qui est incomplète, pas le serveur qui est en panne. */
    @ExceptionHandler({MissingServletRequestParameterException.class, MissingServletRequestPartException.class,
            MissingRequestHeaderException.class})
    public ResponseEntity<Map<String, Object>> traiterElementAbsent(Exception ex, HttpServletRequest requete) {
        log.warn("Requête incomplète sur {} : {}", requete.getRequestURI(), ex.getMessage());
        String message = switch (ex) {
            case MissingServletRequestParameterException parametre ->
                    "Le paramètre « " + parametre.getParameterName() + " » est obligatoire.";
            case MissingServletRequestPartException partie ->
                    "L'élément « " + partie.getRequestPartName() + " » est obligatoire.";
            default -> "L'en-tête « " + ((MissingRequestHeaderException) ex).getHeaderName() + " » est obligatoire.";
        };
        return reponse(HttpStatus.BAD_REQUEST, "REQUETE_INVALIDE", message, null, requete);
    }

    /** Navigateur parti pendant une réponse asynchrone (flux temps réel) : plus personne à qui répondre. */
    @ExceptionHandler({
            org.springframework.web.context.request.async.AsyncRequestNotUsableException.class,
            org.springframework.web.context.request.async.AsyncRequestTimeoutException.class
    })
    public void traiterFluxInterrompu(Exception ex, HttpServletRequest requete) {
        log.debug("Réponse interrompue sur {} : {}", requete.getRequestURI(), ex.getMessage());
    }

    /** Exceptions déjà porteuses d'un statut, levées par le code d'infrastructure. */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> traiterStatut(
            ResponseStatusException ex, HttpServletRequest requete) {
        HttpStatus statut = HttpStatus.valueOf(ex.getStatusCode().value());
        String message = ex.getReason() == null ? statut.getReasonPhrase() : ex.getReason();
        log.warn("{} sur {} : {}", statut.value(), requete.getRequestURI(), message);
        return reponse(statut, "ERREUR_" + statut.value(), message, null, requete);
    }

    /**
     * Filet de sécurité.
     *
     * <p>Le message réel part au journal avec sa trace ; le client reçoit un
     * texte neutre. Une exception non prévue est un défaut à corriger, pas une
     * information à publier.</p>
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> traiterInattendu(Exception ex, HttpServletRequest requete) {
        log.error("Erreur non traitée sur {}", requete.getRequestURI(), ex);
        return reponse(HttpStatus.INTERNAL_SERVER_ERROR, "ERREUR_INTERNE",
                "Une erreur interne est survenue.", null, requete);
    }

    private ResponseEntity<Map<String, Object>> reponse(
            HttpStatus statut, String code, String message,
            Map<String, String> champs, HttpServletRequest requete) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("timestamp", Instant.now().toString());
        corps.put("status", statut.value());
        corps.put("code", code);
        corps.put("message", message == null ? statut.getReasonPhrase() : message);
        corps.put("path", requete.getRequestURI());
        if (champs != null && !champs.isEmpty()) {
            corps.put("errors", champs);
        }
        return ResponseEntity.status(statut).body(corps);
    }
}
