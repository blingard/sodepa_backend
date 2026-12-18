package com.sodepa.erp.workflow.application.operations;

import com.sodepa.erp.utils.Permissions;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Opération qui ne s'exécute qu'au terme d'un circuit de validation.
 *
 * <p>Appelée depuis un écran, la méthode n'écrit rien : la demande part
 * dans le circuit {@code WF-<operation>} (à défaut, le circuit standard) et
 * la réponse est un 202 « demande soumise ». Quand le dernier valideur
 * approuve, le moteur exécute la méthode avec les mêmes arguments, au nom
 * de l'auteur. Un rejet n'exécute rien.</p>
 *
 * <p>Les arguments doivent se relire en JSON (DTO, identifiants, dates,
 * énumérations) : un fichier envoyé ne peut pas attendre une validation.</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface SousCircuit {

    /** Code de l'opération, unique : il désigne aussi son circuit, {@code WF-<code>}. */
    String operation();

    /** Ce que fait l'opération, tel que le valideur le lit dans sa boîte. */
    String libelle();

    /** Droits dont l'un suffit pour demander l'opération ; ce sont ceux que la méthode vérifie. */
    Permissions[] permission();

    /** Droit exigé du valideur final. */
    Permissions decision();

    /**
     * Rang de l'argument qui identifie l'objet visé, pour refuser une seconde
     * demande sur le même objet ; -1 si l'opération ne vise pas un objet unique.
     */
    int objet() default -1;

    /**
     * Type de l'entité que l'opération crée, tel que le nomme sa règle de
     * création ({@link com.sodepa.erp.share.doublons.RegleDeCreation#type()}) ;
     * vide si l'opération ne crée rien. Quand il est donné, la demande passe
     * par le contrôle unique de la création : refus, doublon à motiver
     * ({@code motifDoublon} du formulaire), clé gardée pour les créations
     * suivantes ; et la création réelle, à l'approbation, est contrôlée de
     * nouveau.
     */
    String creation() default "";

    /** Rang de l'argument qui porte le formulaire de création. */
    int formulaire() default 0;
}
