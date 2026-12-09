package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.configuration.RabbitMqConfig;
import com.sodepa.erp.ged.core.application.GedOcrProcessingService;
import com.sodepa.erp.ged.core.application.GedSearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consommateurs RabbitMQ traitant le pipeline asynchrone GED (extraction OCR + indexation plein texte).
 */
@Component
@RequiredArgsConstructor
public class GedPipelineRabbitListener {

    private final GedOcrProcessingService ocrProcessingService;
    private final GedSearchService searchService;

    @RabbitListener(queues = RabbitMqConfig.GED_OCR_QUEUE)
    public void consumeOcrTask(GedPipelineDispatchMessage message) {
        if (message == null || message.documentId() == null) {
            return;
        }
        ocrProcessingService.processVersionOcr(message.documentId(), message.versionId());
    }

    @RabbitListener(queues = RabbitMqConfig.GED_INDEX_QUEUE)
    public void consumeIndexTask(GedPipelineDispatchMessage message) {
        if (message == null) {
            return;
        }
        if (message.folderAclChanged() && message.dossierId() != null) {
            searchService.reindexFolderSubtree(message.tenantId(), message.dossierId());
            return;
        }
        if (message.documentId() == null) {
            return;
        }
        if (message.deleted()) {
            searchService.deleteDocumentFromIndex(message.documentId());
        } else {
            searchService.indexDocumentById(message.documentId());
        }
    }
}
