package com.sodepa.erp.audit.application;

import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.audit.infrastructure.repo.DuckDbAuditManager;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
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
        return activities.stream().map(AuditConsultationService::normaliserActivite).toList();
    }

    /** Transactions financières archivées dans ClickHouse. */
    public List<Map<String, Object>> transactionsArchivees(int limit) {
        utilsService.hasPermission(Permissions.AUDIT_GLOBAL_READ);
        return clickHouseManager.listTransactions(borner(limit)).stream()
                .map(AuditConsultationService::normaliserTransaction)
                .toList();
    }

    /** Activités de tous les utilisateurs archivées dans ClickHouse. */
    public List<Map<String, Object>> activitesArchivees(int limit) {
        utilsService.hasPermission(Permissions.AUDIT_GLOBAL_READ);
        return clickHouseManager.listActivities(borner(limit)).stream()
                .map(AuditConsultationService::normaliserActivite)
                .toList();
    }

    static Map<String, Object> normaliserActivite(Map<String, Object> raw) {
        Map<String, Object> row = new LinkedHashMap<>(raw);
        String method = premierTexte(raw, "method", "httpMethod");
        String path = premierTexte(raw, "path", "uri");
        String status = premierTexte(raw, "responseStatus", "status");
        String username = premierTexte(raw, "username", "user_name");
        String userId = premierTexte(raw, "userId", "user_id");
        String action = premierTexte(raw, "action");
        if (action == null) {
            action = status != null ? "HTTP " + status : (method != null ? method : "ACTION");
        }
        String details = premierTexte(raw, "details", "description");
        if (details == null) {
            String query = premierTexte(raw, "queryString");
            String ip = premierTexte(raw, "remoteIp", "ip_address");
            StringBuilder sb = new StringBuilder();
            if (status != null) {
                sb.append("Statut ").append(status);
            }
            if (query != null) {
                if (!sb.isEmpty()) sb.append(" · ");
                sb.append('?').append(query);
            }
            if (ip != null) {
                if (!sb.isEmpty()) sb.append(" · ");
                sb.append("IP ").append(ip);
            }
            details = sb.isEmpty() ? null : sb.toString();
        }
        if (method != null) row.putIfAbsent("method", method);
        if (path != null) row.putIfAbsent("path", path);
        if (action != null) row.putIfAbsent("action", action);
        if (details != null) row.putIfAbsent("details", details);
        if (username != null) row.putIfAbsent("username", username);
        if (userId != null) row.putIfAbsent("userId", userId);
        return row;
    }

    static Map<String, Object> normaliserTransaction(Map<String, Object> raw) {
        Map<String, Object> row = new LinkedHashMap<>(raw);
        Object date = raw.getOrDefault("dateEcriture", raw.get("date_comptable"));
        if (date != null) row.putIfAbsent("dateEcriture", date);
        Object compte = raw.getOrDefault("compteCode", raw.get("compte_code"));
        if (compte != null) row.putIfAbsent("compteCode", compte);
        String ref = premierTexte(raw, "refEcriture", "ref_ecriture", "numero_piece");
        if (ref == null) {
            String id = premierTexte(raw, "id");
            ref = id != null && id.length() >= 8 ? "TX-" + id.substring(0, 8).toUpperCase() : "—";
        }
        row.putIfAbsent("refEcriture", ref);
        String journal = premierTexte(raw, "codeJournal", "code_journal");
        row.putIfAbsent("codeJournal", journal != null ? journal : "—");
        return row;
    }

    private static String premierTexte(Map<String, Object> raw, String... cles) {
        for (String cle : cles) {
            Object v = raw.get(cle);
            if (v != null) {
                String s = String.valueOf(v).trim();
                if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) {
                    return s;
                }
            }
        }
        return null;
    }

    private static int borner(int limit) {
        return Math.max(1, Math.min(limit, LIMITE_MAX));
    }
}
