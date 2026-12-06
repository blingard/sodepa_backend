package com.sodepa.erp.share.erreurs;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * Erreur applicative portant son propre statut HTTP.
 *
 * <p>
 * Le projet ne disposait d'aucun gestionnaire d'exceptions : toute
 * {@code RuntimeException} devenait un 500. Un refus de droits, un identifiant
 * déjà pris et une panne réelle arrivaient au client sous la même forme, et
 * aucun front ne pouvait les distinguer.
 * </p>
 *
 * <p>
 * Le {@code code} est destiné au programme appelant — stable, non traduit — là
 * où le message s'adresse à l'utilisateur.
 * </p>
 *
 * <p>
 * Les {@code details} portent les valeurs dont le client a besoin pour agir
 * sans relire le message : le disponible restant d'une ligne refusée, par
 * exemple. Ils sont rendus tels quels dans la réponse, sous {@code details}.
 * </p>
 */
@Getter
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Map<String, Object> details;

    protected ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, Map.of());
    }

    protected ApiException(HttpStatus status, String code, String message, Map<String, Object> details) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details == null ? Map.of() : Map.copyOf(details);
    }
}
