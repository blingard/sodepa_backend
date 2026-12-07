package com.sodepa.erp.share.erreurs;

import org.springframework.http.HttpStatus;

/**
 * Un service dont dépend l'opération (stockage des documents, par exemple)
 * ne répond pas.
 *
 * <p>503 et non 500 : rien ne cloche dans la demande ni dans l'application,
 * et réessayer plus tard a un sens.</p>
 */
public class ServiceIndisponibleException extends ApiException {

    /**
     * @param code    code stable, en majuscules (par exemple {@code DOCUMENT_INDISPONIBLE})
     * @param message message en français destiné à l'utilisateur
     */
    public ServiceIndisponibleException(String code, String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, code, message);
    }
}
