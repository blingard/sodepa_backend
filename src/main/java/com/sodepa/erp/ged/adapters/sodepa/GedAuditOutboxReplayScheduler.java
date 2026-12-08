package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditOutboxEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditOutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Planificateur protégé par ShedLock rejouant vers ClickHouse les entrées {@code ged_audit_outbox} en attente.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "ged.analytics", name = "provider", havingValue = "clickhouse", matchIfMissing = true)
public class GedAuditOutboxReplayScheduler {

    private final GedAuditOutboxRepository outboxRepository;
    private final ClickHouseManager clickHouseManager;
    private final ClickHouseGedAnalyticsAdapter analyticsAdapter;
    private final GedProperties properties;

    @Scheduled(cron = "${ged.analytics.outbox-replay-cron:0 */1 * * * *}")
    @SchedulerLock(name = "gedAuditOutboxReplay", lockAtMostFor = "PT2M", lockAtLeastFor = "PT5S")
    public void replayPendingGedAnalytics() {
        int maxRetries = Math.max(1, properties.getAnalytics().getOutboxMaxRetries());
        int batchSize = Math.max(1, Math.min(properties.getAnalytics().getOutboxBatchSize(), 500));

        List<GedAuditOutboxEntity> pending = outboxRepository
                .findBySyncedFalseAndRetryCountLessThanOrderByCreatedAtAsc(maxRetries, PageRequest.of(0, batchSize));
        if (pending.isEmpty()) {
            return;
        }
        if (!clickHouseManager.probeAvailability()) {
            log.debug("[GED-OUTBOX] ClickHouse indisponible — {} entrée(s) restent en file d'attente.", pending.size());
            return;
        }

        int replayed = 0;
        for (GedAuditOutboxEntity entry : pending) {
            if (analyticsAdapter.replayOutboxEntry(entry.getId())) {
                replayed++;
            }
        }
        if (replayed > 0) {
            log.info("[GED-OUTBOX] {} événement(s) GED/GEC rejoué(s) vers ClickHouse.", replayed);
        }
    }
}
