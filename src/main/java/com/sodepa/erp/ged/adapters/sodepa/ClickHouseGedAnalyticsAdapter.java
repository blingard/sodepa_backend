package com.sodepa.erp.ged.adapters.sodepa;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.inputs.MakerCheckerMessageInput;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditOutboxEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditOutboxRepository;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Adaptateur analytique ClickHouse du module GED utilisant Outbox PostgreSQL + RabbitMQ {@code AFTER_COMMIT}.
 * <p>
 * Actif par défaut lorsque {@code ged.analytics.provider=clickhouse}. En cas d'indisponibilité de
 * ClickHouse ou de RabbitMQ, aucune opération GED/GEC n'est bloquée : les événements restent en
 * {@code ged_audit_outbox} pour rejeu automatique dès le rétablissement du service.
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ged.analytics", name = "provider", havingValue = "clickhouse", matchIfMissing = true)
public class ClickHouseGedAnalyticsAdapter implements GedAuditAnalyticsPort {

    static final String TYPE_AUDIT_EVENT = "AUDIT_EVENT";
    static final String TYPE_COURRIER_METRIC = "COURRIER_METRIC";
    static final String TYPE_STORAGE_SNAPSHOT = "STORAGE_SNAPSHOT";
    static final String TYPE_MAKER_CHECKER = "MAKER_CHECKER";

    private final GedAuditOutboxRepository outboxRepository;
    private final ClickHouseManager clickHouseManager;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public void recordAuditEvent(GedAnalyticsAuditEvent event) {
        if (event == null) {
            return;
        }
        UUID id = event.eventId() != null ? event.eventId() : UUID.randomUUID();
        Instant horodatage = event.horodatage() != null ? event.horodatage() : Instant.now();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", id.toString());
        payload.put("tenantId", safeText(event.tenantId(), "default"));
        payload.put("documentId", event.documentId() != null ? event.documentId().toString() : null);
        payload.put("versionId", event.versionId() != null ? event.versionId().toString() : null);
        payload.put("action", safeText(event.action(), "UNKNOWN"));
        payload.put("acteurId", event.acteurId());
        payload.put("acteurUsername", event.acteurUsername());
        payload.put("uniteCode", event.uniteCode());
        payload.put("niveauConfidentialite", event.niveauConfidentialite() != null ? event.niveauConfidentialite().name() : null);
        payload.put("statutCycleVie", event.statutCycleVie() != null ? event.statutCycleVie().name() : null);
        payload.put("publicExterne", event.publicExterne());
        payload.put("succes", event.succes());
        payload.put("adresseIp", event.adresseIp());
        payload.put("details", event.details());
        payload.put("horodatage", horodatage.toString());

        persistAndPublishOutbox(TYPE_AUDIT_EVENT, payload);
    }

    @Override
    @Transactional
    public void recordCourrierMetric(GedCourrierMetricEvent metric) {
        if (metric == null) {
            return;
        }
        UUID id = metric.metricId() != null ? metric.metricId() : UUID.randomUUID();
        Instant horodatage = metric.horodatage() != null ? metric.horodatage() : Instant.now();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("metricId", id.toString());
        payload.put("tenantId", safeText(metric.tenantId(), "default"));
        payload.put("courrierId", (metric.courrierId() != null ? metric.courrierId() : UUID.randomUUID()).toString());
        payload.put("documentId", (metric.documentId() != null ? metric.documentId() : UUID.randomUUID()).toString());
        payload.put("sens", metric.sens() != null ? metric.sens().name() : "ARRIVEE");
        payload.put("uniteCode", safeText(metric.uniteCode(), "SERV_COURRIER"));
        payload.put("priorite", metric.priorite());
        payload.put("statutSla", safeText(metric.statutSla(), "A_TEMPS"));
        payload.put("delaiImputationHeures", metric.delaiImputationHeures());
        payload.put("delaiTraitementHeures", metric.delaiTraitementHeures());
        payload.put("correspondantId", metric.correspondantId() != null ? metric.correspondantId().toString() : null);
        payload.put("horodatage", horodatage.toString());

        persistAndPublishOutbox(TYPE_COURRIER_METRIC, payload);
    }

    @Override
    @Transactional
    public void recordStorageSnapshot(GedStorageSnapshotEvent snapshot) {
        if (snapshot == null) {
            return;
        }
        UUID id = snapshot.snapshotId() != null ? snapshot.snapshotId() : UUID.randomUUID();
        LocalDate date = snapshot.snapshotDate() != null ? snapshot.snapshotDate() : LocalDate.now();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("snapshotId", id.toString());
        payload.put("tenantId", safeText(snapshot.tenantId(), "default"));
        payload.put("snapshotDate", date.toString());
        payload.put("typeDocumentCode", safeText(snapshot.typeDocumentCode(), "ALL"));
        payload.put("niveauConfidentialite",
                snapshot.niveauConfidentialite() != null ? snapshot.niveauConfidentialite().name() : "PUBLIC_INTERNE");
        payload.put("nbDocuments", snapshot.nbDocuments());
        payload.put("nbVersions", snapshot.nbVersions());
        payload.put("tailleTravailOctets", snapshot.tailleTravailOctets());
        payload.put("tailleArchivesWormOctets", snapshot.tailleArchivesWormOctets());
        payload.put("nbOcrSucces", snapshot.nbOcrSucces());
        payload.put("nbOcrEchec", snapshot.nbOcrEchec());
        payload.put("nbDuaEchue30j", snapshot.nbDuaEchue30j());
        payload.put("nbDuaEchue90j", snapshot.nbDuaEchue90j());
        payload.put("nbDuaEchue365j", snapshot.nbDuaEchue365j());

        persistAndPublishOutbox(TYPE_STORAGE_SNAPSHOT, payload);
    }

    @Override
    @Transactional
    public void recordMakerCheckerEvent(GedMakerCheckerEvent event) {
        if (event == null) {
            return;
        }
        UUID id = event.eventId() != null ? event.eventId() : UUID.randomUUID();
        Instant horodatage = event.horodatage() != null ? event.horodatage() : Instant.now();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", id.toString());
        payload.put("entityName", safeText(event.entityName(), "GED_BORDEREAU_ELIMINATION"));
        payload.put("entityPk", event.entityPk());
        payload.put("makerId", event.makerId());
        payload.put("checkerId", event.checkerId());
        payload.put("details", event.payload());
        payload.put("horodatage", horodatage.toString());

        persistAndPublishOutbox(TYPE_MAKER_CHECKER, payload);
    }

    @Override
    public List<Map<String, Object>> queryRecentAuditEvents(String tenantId, int limit) {
        return clickHouseManager.listGedAuditEvents(tenantId, limit);
    }

    @Override
    public List<Map<String, Object>> queryCourrierSlaKpis(String uniteCode, int limit) {
        return clickHouseManager.listGecCourrierSlaKpis(uniteCode, limit);
    }

    /**
     * Tente de pousser une entrée Outbox dans ClickHouse ; en cas d'échec, incrémente {@code retryCount}
     * sans lever d'exception bloquante afin de permettre le rejeu ultérieur.
     */
    public boolean replayOutboxEntry(UUID outboxId) {
        if (outboxId == null) {
            return false;
        }
        GedAuditOutboxEntity entity = outboxRepository.findById(outboxId).orElse(null);
        if (entity == null || entity.isSynced()) {
            return false;
        }
        try {
            dispatchPayloadToClickHouse(entity.getEventType(), entity.getPayload());
            entity.setSynced(true);
            entity.setSyncedAt(Instant.now());
            entity.setLastError(null);
            outboxRepository.save(entity);
            return true;
        } catch (Exception ex) {
            entity.setRetryCount(entity.getRetryCount() + 1);
            entity.setLastError(truncateError(ex));
            outboxRepository.save(entity);
            log.warn("[GED-OUTBOX] Réplication ClickHouse différée pour {} (tentative {}) : {}",
                    outboxId, entity.getRetryCount(), entity.getLastError());
            return false;
        }
    }

    private void persistAndPublishOutbox(String eventType, Map<String, Object> payload) {
        GedAuditOutboxEntity entity = GedAuditOutboxEntity.builder()
                .id(UUID.randomUUID())
                .eventType(eventType)
                .payload(payload)
                .synced(false)
                .retryCount(0)
                .createdAt(Instant.now())
                .build();
        GedAuditOutboxEntity saved = outboxRepository.save(entity);
        eventPublisher.publishEvent(new GedAuditOutboxCreatedEvent(saved.getId(), saved.getEventType()));
    }

    private void dispatchPayloadToClickHouse(String eventType, Map<String, Object> payload) throws Exception {
        if (payload == null) {
            throw new IllegalStateException("Charge utile Outbox GED absente.");
        }
        switch (eventType) {
            case TYPE_AUDIT_EVENT -> clickHouseManager.saveGedAuditEvent(
                    asUuid(payload.get("eventId")),
                    asString(payload.get("tenantId")),
                    asUuid(payload.get("documentId")),
                    asUuid(payload.get("versionId")),
                    asString(payload.get("action")),
                    asString(payload.get("acteurId")),
                    asString(payload.get("acteurUsername")),
                    asString(payload.get("uniteCode")),
                    asString(payload.get("niveauConfidentialite")),
                    asString(payload.get("statutCycleVie")),
                    asBoolean(payload.get("publicExterne")),
                    asBoolean(payload.get("succes")),
                    asString(payload.get("adresseIp")),
                    serializeDetails(payload.get("details")),
                    asInstant(payload.get("horodatage"))
            );
            case TYPE_COURRIER_METRIC -> clickHouseManager.saveGecCourrierMetric(
                    asUuid(payload.get("metricId")),
                    asString(payload.get("tenantId")),
                    asUuid(payload.get("courrierId")),
                    asUuid(payload.get("documentId")),
                    asString(payload.get("sens")),
                    asString(payload.get("uniteCode")),
                    asString(payload.get("priorite")),
                    asString(payload.get("statutSla")),
                    asDouble(payload.get("delaiImputationHeures")),
                    asDouble(payload.get("delaiTraitementHeures")),
                    asUuid(payload.get("correspondantId")),
                    asInstant(payload.get("horodatage"))
            );
            case TYPE_STORAGE_SNAPSHOT -> clickHouseManager.saveGedStorageSnapshot(
                    asUuid(payload.get("snapshotId")),
                    asString(payload.get("tenantId")),
                    asLocalDate(payload.get("snapshotDate")),
                    asString(payload.get("typeDocumentCode")),
                    asString(payload.get("niveauConfidentialite")),
                    asLong(payload.get("nbDocuments")),
                    asLong(payload.get("nbVersions")),
                    asLong(payload.get("tailleTravailOctets")),
                    asLong(payload.get("tailleArchivesWormOctets")),
                    asLong(payload.get("nbOcrSucces")),
                    asLong(payload.get("nbOcrEchec")),
                    asLong(payload.get("nbDuaEchue30j")),
                    asLong(payload.get("nbDuaEchue90j")),
                    asLong(payload.get("nbDuaEchue365j"))
            );
            case TYPE_MAKER_CHECKER -> clickHouseManager.saveMakerChecker(
                    MakerCheckerMessageInput.builder()
                            .id(asUuid(payload.get("eventId")))
                            .entityName(asString(payload.get("entityName")))
                            .entityPk(asString(payload.get("entityPk")))
                            .payload(serializeDetails(payload.get("details")))
                            .maker_id(asString(payload.get("makerId")))
                            .checker_id(asString(payload.get("checkerId")))
                            .timestamp(LocalDateTime.ofInstant(asInstant(payload.get("horodatage")), ZoneOffset.UTC))
                            .build()
            );
            default -> throw new IllegalArgumentException("Type d'événement Outbox GED inconnu : " + eventType);
        }
    }

    private String serializeDetails(Object details) throws JsonProcessingException {
        if (details == null) {
            return null;
        }
        return objectMapper.writeValueAsString(details);
    }

    private static String safeText(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }

    private static String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static UUID asUuid(Object value) {
        if (value == null) {
            return null;
        }
        String str = String.valueOf(value);
        return str.isBlank() ? null : UUID.fromString(str);
    }

    private static Instant asInstant(Object value) {
        if (value == null) {
            return Instant.now();
        }
        return Instant.parse(String.valueOf(value));
    }

    private static LocalDate asLocalDate(Object value) {
        if (value == null) {
            return LocalDate.now();
        }
        return LocalDate.parse(String.valueOf(value));
    }

    private static boolean asBoolean(Object value) {
        return value instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(value));
    }

    private static Double asDouble(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof Number n ? n.doubleValue() : Double.valueOf(String.valueOf(value));
    }

    private static long asLong(Object value) {
        if (value == null) {
            return 0L;
        }
        return value instanceof Number n ? n.longValue() : Long.parseLong(String.valueOf(value));
    }

    private static String truncateError(Exception ex) {
        String raw = ex.getClass().getSimpleName() + (ex.getMessage() != null ? ": " + ex.getMessage() : "");
        return raw.length() <= 1000 ? raw : raw.substring(0, 1000);
    }
}
