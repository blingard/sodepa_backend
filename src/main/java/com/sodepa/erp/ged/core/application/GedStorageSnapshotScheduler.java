package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort.GedStorageSnapshotEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tâche planifiée ShedLock générant les snapshots quotidiens de volumétrie MinIO,
 * de taux de succès/échec OCR et d'échéances DUA à 30/90/365 jours vers {@link GedAuditAnalyticsPort}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GedStorageSnapshotScheduler {

    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedAuditAnalyticsPort analyticsPort;

    @Scheduled(cron = "${ged.analytics.storage-snapshot-cron:0 15 2 * * *}")
    @SchedulerLock(name = "gedStorageSnapshotDaily", lockAtMostFor = "PT10M", lockAtLeastFor = "PT15S")
    @Transactional(readOnly = true)
    public void runDailySnapshots() {
        int count = captureDailySnapshots(LocalDate.now());
        if (count > 0) {
            log.info("[GED-SNAPSHOT] {} snapshot(s) de stockage & OCR émis vers ClickHouse.", count);
        }
    }

    @Transactional(readOnly = true)
    public int captureDailySnapshots(LocalDate snapshotDate) {
        LocalDate date = snapshotDate != null ? snapshotDate : LocalDate.now();
        List<GedDocumentEntity> allDocs = documentRepository.findAll();
        if (allDocs.isEmpty()) {
            return 0;
        }

        List<GedDocumentVersionEntity> allVersions = versionRepository.findAll();
        Map<UUID, List<GedDocumentVersionEntity>> versionsByDoc = new HashMap<>();
        for (GedDocumentVersionEntity v : allVersions) {
            if (v.getDocument() != null) {
                versionsByDoc.computeIfAbsent(v.getDocument().getId(), k -> new java.util.ArrayList<>()).add(v);
            }
        }

        record GroupKey(String tenantId, String typeCode, ConfidentialityLevel level) {
        }
        class Bucket {
            long nbDocs = 0;
            long nbVersions = 0;
            long workingBytes = 0;
            long wormBytes = 0;
            long ocrOk = 0;
            long ocrFail = 0;
            long dua30 = 0;
            long dua90 = 0;
            long dua365 = 0;
        }

        LocalDate limit30 = date.plusDays(30);
        LocalDate limit90 = date.plusDays(90);
        LocalDate limit365 = date.plusDays(365);
        Map<GroupKey, Bucket> buckets = new LinkedHashMap<>();

        for (GedDocumentEntity doc : allDocs) {
            String tenant = doc.getTenantId() != null ? doc.getTenantId() : "default";
            String typeCode = doc.getTypeDocument() != null ? doc.getTypeDocument().getCode() : "INCONNU";
            ConfidentialityLevel level = doc.getNiveauConfidentialite() != null
                    ? doc.getNiveauConfidentialite()
                    : ConfidentialityLevel.PUBLIC_INTERNE;

            Bucket b = buckets.computeIfAbsent(new GroupKey(tenant, typeCode, level), k -> new Bucket());
            b.nbDocs++;

            LocalDate finDua = doc.getDateFinDua();
            if (finDua != null) {
                if (!finDua.isAfter(limit30)) {
                    b.dua30++;
                }
                if (!finDua.isAfter(limit90)) {
                    b.dua90++;
                }
                if (!finDua.isAfter(limit365)) {
                    b.dua365++;
                }
            }

            List<GedDocumentVersionEntity> docVersions = versionsByDoc.getOrDefault(doc.getId(), List.of());
            for (GedDocumentVersionEntity ver : docVersions) {
                b.nbVersions++;
                if (ver.isEstWormVerrouille()) {
                    b.wormBytes += Math.max(0L, ver.getTailleOctets());
                } else {
                    b.workingBytes += Math.max(0L, ver.getTailleOctets());
                }
                if ("TERMINE".equalsIgnoreCase(ver.getStatutOcr())) {
                    b.ocrOk++;
                } else if ("ECHEC".equalsIgnoreCase(ver.getStatutOcr())) {
                    b.ocrFail++;
                }
            }
        }

        int emitted = 0;
        for (Map.Entry<GroupKey, Bucket> entry : buckets.entrySet()) {
            GroupKey k = entry.getKey();
            Bucket b = entry.getValue();
            try {
                analyticsPort.recordStorageSnapshot(new GedStorageSnapshotEvent(
                        UUID.randomUUID(),
                        k.tenantId(),
                        date,
                        k.typeCode(),
                        k.level(),
                        b.nbDocs,
                        b.nbVersions,
                        b.workingBytes,
                        b.wormBytes,
                        b.ocrOk,
                        b.ocrFail,
                        b.dua30,
                        b.dua90,
                        b.dua365
                ));
                emitted++;
            } catch (Exception ex) {
                log.warn("[GED-SNAPSHOT] Échec d'émission snapshot ({}/{}) : {}",
                        k.tenantId(), k.typeCode(), ex.getMessage());
            }
        }
        return emitted;
    }
}
