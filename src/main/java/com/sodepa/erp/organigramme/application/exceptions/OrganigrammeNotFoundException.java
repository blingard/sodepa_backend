package com.sodepa.erp.organigramme.application.exceptions;

import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;

/**
 * Unité, poste, affectation, version ou type de structure introuvable.
 * <p>
 * Hérite de {@link RessourceIntrouvableException} pour que
 * {@code GestionnaireErreursApi} rende un 404 lisible : en
 * {@code RuntimeException} annotée {@code @ResponseStatus}, elle devenait un 500.
 */
public class OrganigrammeNotFoundException extends RessourceIntrouvableException {
    public OrganigrammeNotFoundException(String message) {
        super(message);
    }
}
