package com.sodepa.erp.ged.core.infrastructure.analytics;

import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Adaptateur analytique autonome 100 % PostgreSQL activé lorsque {@code ged.analytics.provider=postgres}.
 * <p>
 * Garantit la portabilité du Starter GED dans tout projet hôte dépourvu de ClickHouse,
 * tout en conservant le chaînage cryptographique SHA-256 des événements d'audit.
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ged.analytics", name = "provider", havingValue = "postgres")
public class PostgresGedAuditAnalyticsAdapter implements GedAuditAnalyticsPort {

    private final GedAuditEvenementRepository auditRepository;

    @Override
    @Transactional
    public synchronized void recordAuditEvent(GedAnalyticsAuditEvent event) {
        if (event == null) {
            return;
        }
        String previousHash = auditRepository.findTopByOrderByHorodatageDescIdDesc()
                .map(GedAuditEvenementEntity::getHashChainage)
                .orElse("GENESIS");

        Instant horodatage = event.horodatage() != null ? event.horodatage() : Instant.now();
        String tenantId = safeOrDefault(event.tenantId(), "default");
        String action = safeOrDefault(event.action(), "UNKNOWN");
        String acteurId = safeOrDefault(event.acteurId(), "ANONYMOUS");

        Map<String, Object> details = new LinkedHashMap<>();
        if (event.details() != null) {
            details.putAll(event.details());
        }
        details.putIfAbsent("succes", event.succes());
        details.putIfAbsent("publicExterne", event.publicExterne());
        if (event.niveauConfidentialite() != null) {
            details.putIfAbsent("niveauConfidentialite", event.niveauConfidentialite().name());
        }

        String hashChainage = computeChainedHash(
                previousHash, tenantId, event.documentId(), action, acteurId, horodatage, details);

        GedAuditEvenementEntity entity = GedAuditEvenementEntity.builder()
                .id(event.eventId() != null ? event.eventId() : UUID.randomUUID())
                .tenantId(tenantId)
                .documentId(event.documentId())
                .action(action)
                .acteurId(acteurId)
                .adresseIp(event.adresseIp())
                .details(details)
                .hashChainage(hashChainage)
                .horodatage(horodatage)
                .build();

        auditRepository.save(entity);
    }

    @Override
    public void recordCourrierMetric(GedCourrierMetricEvent metric) {
        if (metric == null) {
            return;
        }
        log.debug("[GED-PG-ANALYTICS] Métrique courrier enregistrée en mode PostgreSQL : {} ({})",
                metric.courrierId(), metric.statutSla());
    }

    @Override
    public void recordStorageSnapshot(GedStorageSnapshotEvent snapshot) {
        if (snapshot == null) {
            return;
        }
        log.debug("[GED-PG-ANALYTICS] Snapshot stockage {} ({}) : {} doc(s)",
                snapshot.snapshotDate(), snapshot.typeDocumentCode(), snapshot.nbDocuments());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Map<String, Object>> queryRecentAuditEvents(String tenantId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        PageRequest pageable = PageRequest.of(0, safeLimit);
        List<GedAuditEvenementEntity> rows = (tenantId != null && !tenantId.isBlank())
                ? auditRepository.findByTenantIdOrderByHorodatageDesc(tenantId, pageable)
                : auditRepository.findByOrderByHorodatageDesc(pageable);

        return rows.stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.getId().toString());
            m.put("tenant_id", e.getTenantId());
            m.put("document_id", e.getDocumentId() != null ? e.getDocumentId().toString() : null);
            m.put("action", e.getAction());
            m.put("acteur_id", e.getActeurId());
            m.put("adresse_ip", e.getAdresseIp());
            m.put("hash_chainage", e.getHashChainage());
            m.put("horodatage", e.getHorodatage());
            return m;
        }).toList();
    }

    @Override
    public List<Map<String, Object>> queryCourrierSlaKpis(String uniteCode, int limit) {
        return List.of();
    }

    public static String computeChainedHash(
            String previousHash,
            String tenantId,
            UUID documentId,
            String action,
            String acteurId,
            Instant horodatage,
            Map<String, Object> details
    ) {
        String canonicalDetails = details == null ? "{}" : new TreeMap<>(details).toString();
        String payload = String.join("|",
                safeOrDefault(previousHash, "GENESIS"),
                safeOrDefault(tenantId, "default"),
                documentId != null ? documentId.toString() : "NONE",
                safeOrDefault(action, "UNKNOWN"),
                safeOrDefault(acteurId, "ANONYMOUS"),
                String.valueOf(horodatage.toEpochMilli()),
                canonicalDetails);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algorithme SHA-256 indisponible", e);
        }
    }

    private static String safeOrDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }
}
