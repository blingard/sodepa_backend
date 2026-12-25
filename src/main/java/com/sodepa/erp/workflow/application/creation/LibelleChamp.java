package com.sodepa.erp.workflow.application.creation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Libellé affiché d'un champ de formulaire d'étape, quand celui que l'on
 * tire de son nom Java ne convient pas (sigle, tournure, sens). La clé
 * technique du champ ne change pas.
 *
 * <p>Sans cette annotation, le libellé se fabrique depuis le nom
 * ({@code dateEcheance} → « Date échéance »), accents compris
 * ({@link com.sodepa.erp.workflow.application.MotsAccentues}).</p>
 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface LibelleChamp {

    /** Libellé en français, avec sa majuscule initiale. */
    String value();
}
