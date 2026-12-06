package com.sodepa.erp.organigramme.application.exceptions;

import com.sodepa.erp.share.erreurs.RequeteInvalideException;

/**
 * Déplacement qui ferait d'une unité l'ancêtre d'elle-même.
 * <p>
 * Hérite de {@link RequeteInvalideException} pour que
 * {@code GestionnaireErreursApi} rende un 400 lisible : en
 * {@code RuntimeException} annotée {@code @ResponseStatus}, elle devenait un 500.
 */
public class CyclicDependencyException extends RequeteInvalideException {
    public CyclicDependencyException(String message) {
        super(message);
    }
}
