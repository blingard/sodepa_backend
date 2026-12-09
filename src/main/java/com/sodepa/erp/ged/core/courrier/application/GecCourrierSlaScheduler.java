package com.sodepa.erp.ged.core.courrier.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecImputationEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecCourrierRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecImputationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Tâche planifiée ShedLock de surveillance des échéances SLA du Service Courrier (GEC).
 * Déclenche de manière idempotente :
 * <ul>
 *   <li>une relance préventive à {@code J - relanceAvantEcheanceJours} (défaut J-2) ;</li>
 *   <li>une alerte de dépassement SLA dès que l'échéance est dépassée.</li>
 * </ul>
 */
@Component
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class GecCourrierSlaScheduler {

    private static final List<String> ACTIVE_IMPUTATION_STATUSES = List.of("EN_ATTENTE", "EN_COURS");

    private final GecCourrierRepository courrierRepository;
    private final GecImputationRepository imputationRepository;
    private final GedProperties gedProperties;
    private final GecSupport support;

    @Scheduled(cron = "${ged.courrier.sla-check-cron:0 0/30 * * * *}")
    @SchedulerLock(name = "gecCourrierSlaCheck", lockAtMostFor = "PT5M", lockAtLeastFor = "PT10S")
    @Transactional
    public void runSlaCheck() {
        int notified = evaluateOpenCourrierSla(LocalDate.now());
        if (notified > 0) {
            log.info("[GEC-SLA] {} relance(s)/alerte(s) SLA courrier émise(s).", notified);
        }
    }

    /**
     * Évalue l'ensemble des courriers ouverts dotés d'une échéance SLA à la date donnée.
     *
     * @return nombre de notifications SLA émises
     */
    @Transactional(readOnly = true)
    public int evaluateOpenCourrierSla(LocalDate referenceDate) {
        LocalDate today = referenceDate != null ? referenceDate : LocalDate.now();
        int warnWindowDays = Math.max(0, gedProperties.getCourrier().getRelanceAvantEcheanceJours());

        List<GecCourrierEntity> openCourriers = courrierRepository.findOpenWithSla(GecSupport.CLOSED_COURRIER_STATUSES);
        int dispatched = 0;

        for (GecCourrierEntity courrier : openCourriers) {
            LocalDate echeance = courrier.getDateEcheanceSla();
            if (echeance == null) {
                continue;
            }
            long daysRemaining = ChronoUnit.DAYS.between(today, echeance);
            if (daysRemaining > warnWindowDays) {
                continue;
            }

            boolean overdue = daysRemaining < 0;
            String eventType = overdue ? "GEC_SLA_OVERDUE" : "GEC_SLA_WARNING";
            String metricStatus = overdue ? "EN_RETARD" : "A_RELANCER";
            String prefixKey = overdue ? "SLA-OVERDUE:" : "SLA-WARN:";
            String recipientUnit = resolveNotificationTargetUnit(courrier);

            String subject = overdue
                    ? "ALERTE RETARD SLA courrier " + courrier.getNumeroRegistre()
                    : "Relance échéance SLA courrier " + courrier.getNumeroRegistre() + " (J-" + daysRemaining + ")";
            String body = overdue
                    ? "Le courrier « " + courrier.getDocument().getTitre() + " » (" + courrier.getNumeroRegistre()
                    + ") a dépassé son échéance SLA du " + echeance + "."
                    : "Le courrier « " + courrier.getDocument().getTitre() + " » (" + courrier.getNumeroRegistre()
                    + ") arrive à échéance le " + echeance + " (" + daysRemaining + " jour(s) restant(s)).";

            support.sendNotificationSafe(
                    "Unité " + recipientUnit,
                    subject,
                    body,
                    eventType,
                    courrier.getId(),
                    Map.of(
                            "numeroRegistre", courrier.getNumeroRegistre(),
                            "dateEcheanceSla", echeance.toString(),
                            "uniteCible", recipientUnit
                    ),
                    prefixKey + courrier.getId() + ":" + today
            );
            support.recordCourrierMetricSafe(courrier, recipientUnit, metricStatus, null, null);
            dispatched++;
        }

        return dispatched;
    }

    private String resolveNotificationTargetUnit(GecCourrierEntity courrier) {
        List<GecImputationEntity> activeImps = imputationRepository
                .findByCourrierIdAndStatutIn(courrier.getId(), ACTIVE_IMPUTATION_STATUSES);
        if (!activeImps.isEmpty()) {
            return activeImps.get(activeImps.size() - 1).getUniteDestinataireCode();
        }
        String docUnit = courrier.getDocument().getUniteEmettriceCode();
        return (docUnit != null && !docUnit.isBlank())
                ? docUnit
                : gedProperties.getCourrier().getUniteCourrierCode();
    }
}
