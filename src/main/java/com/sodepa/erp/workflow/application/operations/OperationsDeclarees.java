package com.sodepa.erp.workflow.application.operations;

import java.util.List;

/**
 * Opérations sous circuit déclarées hors de leur classe, pour un module qui
 * ne doit pas dépendre du moteur (le socle GED, extractible en starter).
 *
 * <p>Chaque déclaration désigne une méthode publique par son nom, sur un type
 * dont un bean hérite. Le nom doit y être unique, et chaque déclaration doit
 * trouver sa méthode : sinon l'application ne démarre pas.</p>
 *
 * <p>Seuls les paquets visés par {@link CircuitDesOperations} sont interceptés.</p>
 */
public interface OperationsDeclarees {

    record Declaration(Class<?> type, String methode, RegleOperation regle) {
    }

    List<Declaration> declarations();
}
