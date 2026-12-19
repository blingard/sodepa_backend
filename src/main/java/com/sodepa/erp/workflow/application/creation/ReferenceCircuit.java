package com.sodepa.erp.workflow.application.creation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Champ simple (identifiant ou code) d'une entité ou d'un formulaire qui
 * désigne une autre entité, quand aucun créateur du type ne le déclare dans
 * ses {@link CreateurEntite#references() références} : à une étape de
 * circuit, il se choisit dans la liste avec recherche du type nommé, son
 * existence est contrôlée à la saisie, et son libellé perd le suffixe
 * technique ({@code uniteOrganisationnelleId} → « Unité organisationnelle »).
 *
 * <p>Le type doit être servi par un {@link FournisseurReferences}.</p>
 */
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface ReferenceCircuit {

    /** Type d'entité désigné, tel que le nomme son fournisseur de références (ex. {@code UNITE_ORGANISATIONNELLE}). */
    String value();

    /** Ce que le champ retient de l'entité : son identifiant (par défaut) ou son code. */
    ReferenceCible.Cle cle() default ReferenceCible.Cle.ID;
}
