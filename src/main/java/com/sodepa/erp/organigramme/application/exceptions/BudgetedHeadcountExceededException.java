package com.sodepa.erp.organigramme.application.exceptions;

import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Composant applicatif `BudgetedHeadcountExceededException` du système ERP SODEPA.
 */
@ResponseStatus(HttpStatus.BAD_REQUEST)
public class BudgetedHeadcountExceededException extends RequeteInvalideException {
    public BudgetedHeadcountExceededException(String message) {
        super("EFFECTIF_BUDGETE_ATTEINT", message);
    }
}
