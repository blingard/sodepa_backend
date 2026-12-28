package com.sodepa.erp.budgetaire.plan.application.inputs;

import java.util.UUID;

/**
 * Pièce d'une version du plan.
 *
 * @param versionId  version
 * @param documentId plan signé ou classeur importé, dans la GED
 */
public record DocumentPlanInput(UUID versionId, UUID documentId) {
}
