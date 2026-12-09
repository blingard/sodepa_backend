package com.sodepa.erp.ged.core.spi;

import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.CourrierSens;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Port SPI d'audit analytique haute volumétrie et KPIs GED / Service Courrier (ClickHouse ou repli PostgreSQL).
 */
public interface GedAuditAnalyticsPort {

    void recordAuditEvent(GedAnalyticsAuditEvent event);

    void recordCourrierMetric(GedCourrierMetricEvent metric);

    void recordStorageSnapshot(GedStorageSnapshotEvent snapshot);

    default void recordMakerCheckerEvent(GedMakerCheckerEvent event) {
        // Implémentation par défaut no-op pour les adaptateurs simplifiés.
    }

    List<Map<String, Object>> queryRecentAuditEvents(String tenantId, int limit);

    List<Map<String, Object>> queryCourrierSlaKpis(String uniteCode, int limit);

    record GedAnalyticsAuditEvent(
            UUID eventId,
            String tenantId,
            UUID documentId,
            UUID versionId,
            String action,
            String acteurId,
            String acteurUsername,
            String uniteCode,
            ConfidentialityLevel niveauConfidentialite,
            DocumentLifecycleStatus statutCycleVie,
            boolean publicExterne,
            boolean succes,
            String adresseIp,
            Map<String, Object> details,
            Instant horodatage
    ) {
    }

    record GedCourrierMetricEvent(
            UUID metricId,
            String tenantId,
            UUID courrierId,
            UUID documentId,
            CourrierSens sens,
            String uniteCode,
            String priorite,
            String statutSla,
            Double delaiImputationHeures,
            Double delaiTraitementHeures,
            UUID correspondantId,
            Instant horodatage
    ) {
    }

    record GedStorageSnapshotEvent(
            UUID snapshotId,
            String tenantId,
            LocalDate snapshotDate,
            String typeDocumentCode,
            ConfidentialityLevel niveauConfidentialite,
            long nbDocuments,
            long nbVersions,
            long tailleTravailOctets,
            long tailleArchivesWormOctets,
            long nbOcrSucces,
            long nbOcrEchec,
            long nbDuaEchue30j,
            long nbDuaEchue90j,
            long nbDuaEchue365j
    ) {
    }

    record GedMakerCheckerEvent(
            UUID eventId,
            String entityName,
            String entityPk,
            String makerId,
            String checkerId,
            Map<String, Object> payload,
            Instant horodatage
    ) {
    }
}
