package com.sodepa.erp.ged.core.domain;

import java.util.UUID;

/**
 * Événements de domaine publiés après validation transactionnelle ({@code AFTER_COMMIT})
 * pour orchestrer de manière asynchrone l'extraction OCR, l'indexation plein texte et la répercussion ACL.
 */
public final class GedPipelineEvents {

    private GedPipelineEvents() {
    }

    public record GedDocumentIndexEvent(
            UUID documentId,
            UUID versionId,
            String tenantId,
            boolean runOcr,
            boolean deleted
    ) {
    }

    public record GedFolderAclChangedEvent(
            UUID dossierId,
            String tenantId
    ) {
    }
}
