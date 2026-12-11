package com.sodepa.erp.workflow.application.operations;

import com.sodepa.erp.utils.Permissions;

/**
 * Règle d'une opération sous circuit, qu'elle vienne d'une annotation
 * {@link SousCircuit} ou d'une déclaration {@link OperationsDeclarees}.
 */
public record RegleOperation(String operation, String libelle, Permissions[] permission, Permissions decision, int objet) {

    public static RegleOperation de(SousCircuit a) {
        return new RegleOperation(a.operation(), a.libelle(), a.permission(), a.decision(), a.objet());
    }

    /** Règle d'une opération qui ne vise pas un objet unique. */
    public static RegleOperation de(String operation, String libelle, Permissions droit) {
        return new RegleOperation(operation, libelle, new Permissions[]{droit}, droit, -1);
    }

    /** Règle d'une opération sur l'objet désigné par l'argument de rang {@code objet}. */
    public static RegleOperation surObjet(String operation, String libelle, Permissions droit, int objet) {
        return new RegleOperation(operation, libelle, new Permissions[]{droit}, droit, objet);
    }
}
