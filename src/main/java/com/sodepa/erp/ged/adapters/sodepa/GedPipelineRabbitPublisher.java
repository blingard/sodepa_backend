package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.configuration.RabbitMqConfig;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedFolderAclChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Publie les événements GED (OCR & réindexation OpenSearch/ACL) sur RabbitMQ
 * uniquement après validation définitive de la transaction PostgreSQL ({@code AFTER_COMMIT}).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GedPipelineRabbitPublisher {

    private final RabbitTemplate rabbitTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDocumentEvent(GedDocumentIndexEvent event) {
        if (event == null || event.documentId() == null) {
            return;
        }
        String routingKey = (event.runOcr() && !event.deleted())
                ? RabbitMqConfig.ROUTING_GED_OCR
                : RabbitMqConfig.ROUTING_GED_INDEX;
        GedPipelineDispatchMessage payload = new GedPipelineDispatchMessage(
                event.documentId(),
                event.versionId(),
                event.tenantId(),
                null,
                event.runOcr(),
                event.deleted(),
                false
        );
        sendSafe(routingKey, payload);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onFolderAclChanged(GedFolderAclChangedEvent event) {
        if (event == null || event.dossierId() == null) {
            return;
        }
        GedPipelineDispatchMessage payload = new GedPipelineDispatchMessage(
                null,
                null,
                event.tenantId(),
                event.dossierId(),
                false,
                false,
                true
        );
        sendSafe(RabbitMqConfig.ROUTING_GED_INDEX, payload);
    }

    private void sendSafe(String routingKey, GedPipelineDispatchMessage payload) {
        try {
            rabbitTemplate.convertAndSend(RabbitMqConfig.GED_PIPELINE_EXCHANGE, routingKey, payload);
        } catch (AmqpException ex) {
            log.warn("[GED-PIPELINE] RabbitMQ indisponible lors de la publication ({}) : {}",
                    routingKey, ex.getMessage());
        }
    }
}
