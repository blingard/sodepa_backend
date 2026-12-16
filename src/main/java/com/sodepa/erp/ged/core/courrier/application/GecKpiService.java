package com.sodepa.erp.ged.core.courrier.application;

import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecImputationEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecCourrierRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecImputationRepository;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierKpiDashboardResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierSlaKpiRow;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Service de restitution des KPIs SLA du Service Courrier (GEC).
 * Privilégie la source analytique ClickHouse via {@link GedAuditAnalyticsPort#queryCourrierSlaKpis}
 * et bascule automatiquement sur une agrégation PostgreSQL filtrée par ACL en l'absence de ClickHouse.
 */
@Service
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class GecKpiService {

    private final GecCourrierRepository courrierRepository;
    private final GecImputationRepository imputationRepository;
    private final GedDocumentCoreService documentCoreService;
    private final GedAuditAnalyticsPort analyticsPort;
    private final GedIdentityPort identityPort;
    private final GecSupport support;

    @Transactional(readOnly = true)
    public CourrierKpiDashboardResponse getDashboard(String uniteCode, int limit) {
        GedActor actor = support.requireAnyPermission(
                identityPort, "VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC");
        String tenantId = support.resolveTenant(actor);
        String safeUnite = (uniteCode != null && !uniteCode.isBlank())
                ? uniteCode.trim().toUpperCase(Locale.ROOT)
                : null;
        int safeLimit = Math.max(1, Math.min(limit, 200));

        LocalDate today = LocalDate.now();
        List<GecCourrierEntity> readable = courrierRepository.findAllByTenantIdOrderByRecent(tenantId)
                .stream()
                .filter(c -> support.canAccessCourrier(documentCoreService, actor, c))
                .toList();

        List<UUID> readableIds = readable.stream().map(GecCourrierEntity::getId).toList();
        Map<UUID, List<GecImputationEntity>> impMap = new LinkedHashMap<>();
        if (!readableIds.isEmpty()) {
            for (GecImputationEntity imp : imputationRepository.findByCourrierIdInAndTenantIdOrderByCreeLeAsc(readableIds, tenantId)) {
                impMap.computeIfAbsent(imp.getCourrier().getId(), k -> new ArrayList<>()).add(imp);
            }
        }

        long total = readable.size();
        long closedCount = 0;
        long overdueOpenCount = 0;
        long closedWithinSla = 0;

        for (GecCourrierEntity c : readable) {
            boolean closed = support.isClosedStatus(c.getStatutTraitement());
            if (closed) {
                closedCount++;
                if (c.getDateEcheanceSla() == null || !today.isAfter(c.getDateEcheanceSla())) {
                    closedWithinSla++;
                }
            } else if (c.getDateEcheanceSla() != null && c.getDateEcheanceSla().isBefore(today)) {
                overdueOpenCount++;
            }
        }
        long openCount = total - closedCount;
        long evaluatedForCompliance = closedCount + overdueOpenCount;
        double tauxRespect = evaluatedForCompliance == 0
                ? 100.0
                : Math.round(((closedWithinSla * 100.0) / evaluatedForCompliance) * 10.0) / 10.0;

        List<Map<String, Object>> chRows = analyticsPort.queryCourrierSlaKpis(safeUnite, safeLimit);
        String source;
        List<CourrierSlaKpiRow> breakdown;
        if (chRows != null && !chRows.isEmpty()) {
            source = "CLICKHOUSE";
            breakdown = chRows.stream()
                    .map(GecKpiService::mapClickHouseRow)
                    .limit(safeLimit)
                    .toList();
        } else {
            source = "POSTGRES_FALLBACK";
            breakdown = computePostgresFallbackBreakdown(readable, impMap, safeUnite, today, safeLimit);
        }

        return new CourrierKpiDashboardResponse(
                source,
                total,
                openCount,
                overdueOpenCount,
                closedCount,
                tauxRespect,
                breakdown
        );
    }

    private List<CourrierSlaKpiRow> computePostgresFallbackBreakdown(
            List<GecCourrierEntity> readable,
            Map<UUID, List<GecImputationEntity>> impMap,
            String uniteFilter,
            LocalDate today,
            int limit
    ) {
        record GroupKey(String uniteCode, String sens, String statutSla) {
        }
        class Accumulator {
            long count = 0;
            double sumImpH = 0;
            long countImp = 0;
            double sumTraitH = 0;
            long countTrait = 0;
        }

        Map<GroupKey, Accumulator> groups = new LinkedHashMap<>();
        Instant now = Instant.now();

        for (GecCourrierEntity c : readable) {
            List<GecImputationEntity> imps = impMap.getOrDefault(c.getId(), List.of());
            String unite = !imps.isEmpty()
                    ? imps.get(imps.size() - 1).getUniteDestinataireCode()
                    : (c.getDocument().getUniteEmettriceCode() != null
                    ? c.getDocument().getUniteEmettriceCode()
                    : "SERV_COURRIER");
            if (uniteFilter != null && !uniteFilter.equalsIgnoreCase(unite)) {
                continue;
            }

            boolean closed = support.isClosedStatus(c.getStatutTraitement());
            String slaStatus;
            if (closed) {
                slaStatus = (c.getDateEcheanceSla() == null || !today.isAfter(c.getDateEcheanceSla()))
                        ? "CLOTURE_DANS_DELAI"
                        : "CLOTURE_HORS_DELAI";
            } else if (c.getDateEcheanceSla() != null && c.getDateEcheanceSla().isBefore(today)) {
                slaStatus = "EN_RETARD";
            } else {
                slaStatus = "DANS_DELAI";
            }

            GroupKey key = new GroupKey(unite, c.getSens().name(), slaStatus);
            Accumulator acc = groups.computeIfAbsent(key, k -> new Accumulator());
            acc.count++;

            if (!imps.isEmpty() && c.getDocument().getCreeLe() != null) {
                double hours = Math.max(0.0, Duration.between(c.getDocument().getCreeLe(), imps.get(0).getCreeLe()).toMinutes() / 60.0);
                acc.sumImpH += hours;
                acc.countImp++;
            }
            if (closed && c.getDocument().getCreeLe() != null) {
                Instant endTs = imps.stream()
                        .map(GecImputationEntity::getTraiteeLe)
                        .filter(java.util.Objects::nonNull)
                        .max(Instant::compareTo)
                        .orElse(now);
                double traitH = Math.max(0.0, Duration.between(c.getDocument().getCreeLe(), endTs).toMinutes() / 60.0);
                acc.sumTraitH += traitH;
                acc.countTrait++;
            }
        }

        return groups.entrySet().stream()
                .map(entry -> {
                    Accumulator acc = entry.getValue();
                    double avgImp = acc.countImp == 0 ? 0.0 : roundOneDecimal(acc.sumImpH / acc.countImp);
                    double avgTrait = acc.countTrait == 0 ? 0.0 : roundOneDecimal(acc.sumTraitH / acc.countTrait);
                    return new CourrierSlaKpiRow(
                            entry.getKey().uniteCode(),
                            entry.getKey().sens(),
                            entry.getKey().statutSla(),
                            acc.count,
                            avgImp,
                            avgTrait
                    );
                })
                .sorted(Comparator.comparingLong(CourrierSlaKpiRow::total).reversed())
                .limit(limit)
                .toList();
    }

    private static CourrierSlaKpiRow mapClickHouseRow(Map<String, Object> row) {
        return new CourrierSlaKpiRow(
                String.valueOf(row.getOrDefault("unite_code", "GEN")),
                String.valueOf(row.getOrDefault("sens", "ARRIVEE")),
                String.valueOf(row.getOrDefault("statut_sla", "ENREGISTRE")),
                toLong(row.get("total")),
                roundOneDecimal(toDouble(row.get("avg_imputation_h"))),
                roundOneDecimal(toDouble(row.get("avg_traitement_h")))
        );
    }

    private static long toLong(Object val) {
        if (val instanceof Number n) {
            return n.longValue();
        }
        return 0L;
    }

    private static double toDouble(Object val) {
        if (val instanceof Number n) {
            double d = n.doubleValue();
            return Double.isFinite(d) ? d : 0.0;
        }
        return 0.0;
    }

    private static double roundOneDecimal(double val) {
        return Math.round(val * 10.0) / 10.0;
    }
}
