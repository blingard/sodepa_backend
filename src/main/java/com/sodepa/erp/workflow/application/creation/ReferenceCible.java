package com.sodepa.erp.workflow.application.creation;

/**
 * Entité qu'un champ désigne, et ce que le champ en retient : son identifiant
 * ou son code.
 */
public record ReferenceCible(String type, Cle cle) {

    public enum Cle { ID, CODE }

    public static ReferenceCible parId(String type) {
        return new ReferenceCible(type, Cle.ID);
    }

    public static ReferenceCible parCode(String type) {
        return new ReferenceCible(type, Cle.CODE);
    }
}
