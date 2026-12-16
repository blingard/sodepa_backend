package com.sodepa.erp.workflow.application.creation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Champ d'entité qu'un circuit ne propose jamais de modifier : sa valeur
 * relève des règles du module (montant recalculé, numéro attribué…).
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface NonModifiableParCircuit {
}
