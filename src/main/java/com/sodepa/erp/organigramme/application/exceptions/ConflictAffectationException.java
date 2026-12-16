package com.sodepa.erp.organigramme.application.exceptions;

import com.sodepa.erp.share.erreurs.ConflitMetierException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Composant applicatif `ConflictAffectationException` du système ERP SODEPA.
 */
@ResponseStatus(HttpStatus.CONFLICT)
public class ConflictAffectationException extends ConflitMetierException {
    public ConflictAffectationException(String message) {
        super("AFFECTATION_TITULAIRE_EXISTANTE", message);
    }
}
