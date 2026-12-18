package com.sodepa.erp.workflow.application.operations;

import com.sodepa.erp.utils.Permissions;

/**
 * Règle d'une opération sous circuit, qu'elle vienne d'une annotation
 * {@link SousCircuit} ou d'une déclaration {@link OperationsDeclarees}.
 */
public record RegleOperation(String operation, String libelle, Permissions[] permission, Permissions decision, int objet,
                             String creation, int formulaire) {

    public RegleOperation(String operation, String libelle, Permissions[] permission, Permissions decision, int objet) {
        this(operation, libelle, permission, decision, objet, "", 0);
    }

    public static RegleOperation de(SousCircuit a) {
        return new RegleOperation(a.operation(), a.libelle(), a.permission(), a.decision(), a.objet(),
                a.creation(), a.formulaire());
    }

    /** Règle d'une opération qui ne vise pas un objet unique. */
    public static RegleOperation de(String operation, String libelle, Permissions droit) {
        return new RegleOperation(operation, libelle, new Permissions[]{droit}, droit, -1);
    }

    /** Règle d'une opération sur l'objet désigné par l'argument de rang {@code objet}. */
    public static RegleOperation surObjet(String operation, String libelle, Permissions droit, int objet) {
        return new RegleOperation(operation, libelle, new Permissions[]{droit}, droit, objet);
    }

    /**
     * Règle d'une opération qui crée une entité de ce type, avec le formulaire
     * en argument de rang {@code formulaire} (voir {@link SousCircuit#creation()}).
     */
    public static RegleOperation creation(String operation, String libelle, Permissions droit, String type, int formulaire) {
        return new RegleOperation(operation, libelle, new Permissions[]{droit}, droit, -1, type, formulaire);
    }

    /** Vrai si l'opération crée une entité, sous le contrôle unique de sa création. */
    public boolean creeUneEntite() {
        return creation != null && !creation.isBlank();
    }
}
