package com.sodepa.erp.ged.core.domain;

import org.springframework.security.access.AccessDeniedException;

/**
 * Exception de refus d'accès du domaine GED (fail-closed).
 */
public class GedAccessDeniedException extends AccessDeniedException {

    public GedAccessDeniedException(String message) {
        super(message);
    }

    public GedAccessDeniedException(String message, Throwable cause) {
        super(message, cause);
    }
}
