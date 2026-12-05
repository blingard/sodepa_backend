package com.sodepa.erp.audit.application;

import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.audit.infrastructure.repo.DuckDbAuditManager;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Consultation des traces d'audit. Les journaux globaux (transactions et
 * activités de tous les utilisateurs) exigent {@link Permissions#AUDIT_GLOBAL_READ},
 * et elle seule : ils s'ouvraient aussi avec la supervision ou le paramétrage du
 * workflow, ou la lecture des fiches utilisateur. L'historique personnel reste
 * ouvert à chacun, car il ne porte que sur la personne du jeton.
 */
@Service
@RequiredArgsConstructor
public class AuditConsultationService {

    /** Plafond d'une lecture des journaux globaux. */
    private static final int LIMITE_MAX = 500;

    private final DuckDbAuditManager duckDbAuditManager;
    private final ClickHouseManager clickHouseManager;
    private final UtilsService utilsService;

    /** Activités récentes de la personne connectée : ClickHouse, sinon le journal local DuckDB. */
    public List<Map<String, Object>> mesActivites() {
        UserData userData = utilsService.getCurrentUserData();
        String userId = (userData.userId() != null && !userData.userId().isBlank())
                ? userData.userId()
                : userData.iamId();
        List<Map<String, Object>> activities = clickHouseManager.listActivitiesForUser(userId, 100);
        if (activities.isEmpty()) {
            activities = duckDbAuditManager.listActivities(userId);
        }
        return activities;
    }

    /** Transactions financières archivées dans ClickHouse. */
    public List<Map<String, Object>> transactionsArchivees(int limit) {
        utilsService.hasPermission(Permissions.AUDIT_GLOBAL_READ);
        return clickHouseManager.listTransactions(borner(limit));
    }

    /** Activités de tous les utilisateurs archivées dans ClickHouse. */
    public List<Map<String, Object>> activitesArchivees(int limit) {
        utilsService.hasPermission(Permissions.AUDIT_GLOBAL_READ);
        return clickHouseManager.listActivities(borner(limit));
    }

    private static int borner(int limit) {
        return Math.max(1, Math.min(limit, LIMITE_MAX));
    }
}
