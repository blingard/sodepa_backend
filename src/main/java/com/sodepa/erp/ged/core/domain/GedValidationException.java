package com.sodepa.erp.ged.core.domain;

/**
 * Exception de validation métier ou de configuration du domaine GED.
 */
public class GedValidationException extends IllegalArgumentException {

    public GedValidationException(String message) {
        super(message);
    }

    public GedValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
