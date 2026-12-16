package com.sodepa.erp.ged.adapters.sodepa;

import java.util.UUID;

/**
 * Message AMQP routé vers {@code sodepa.ged.ocr.queue} ou {@code sodepa.ged.index.queue}.
 */
public record GedPipelineDispatchMessage(
        UUID documentId,
        UUID versionId,
        String tenantId,
        UUID dossierId,
        boolean runOcr,
        boolean deleted,
        boolean folderAclChanged
) {
}
