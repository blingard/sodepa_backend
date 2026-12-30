package com.sodepa.erp.audit.infrastructure.repo;

import com.sodepa.erp.audit.application.inputs.MakerCheckerMessageInput;
import com.sodepa.erp.audit.application.inputs.WorkflowEventMessageInput;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher.TransactionMessage;
import com.sodepa.erp.configuration.RequestTrackingEvent;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Une table du journal d'audit dans ClickHouse, et la façon d'y écrire une trace.
 *
 * @param nom         table
 * @param colonneDate colonne de tri, qui borne la recherche d'une trace déjà écrite
 * @param colonnes    colonnes écrites ; la première est toujours l'identifiant
 * @param date        date de la trace, dans {@code colonneDate}
 * @param complete    faux si une valeur obligatoire manque : la table la refuserait
 * @param valeurs     pose les valeurs des colonnes, identifiant compris
 */
public record TableJournal<T>(String nom, String colonneDate, String colonnes, Function<T, java.util.Date> date,
                              Predicate<T> complete, Valeurs<T> valeurs) {

    /** Pose une trace dans la requête d'insertion. */
    @FunctionalInterface
    public interface Valeurs<T> {
        void poser(PreparedStatement ps, UUID id, T trace) throws SQLException;
    }

    public static final TableJournal<RequestTrackingEvent> ACTIVITES = new TableJournal<>(
            "clickhouse_activities", "timestamp",
            "id, correlationId, sessionId, timestamp, httpMethod, uri, queryString, remoteIp, username, userId, "
                    + "requestHeaders, requestBody, responseStatus, responseHeaders, responseBody, durationMs",
            t -> Timestamp.from(t.timestamp()),
            t -> t.timestamp() != null,
            (ps, id, t) -> {
                ps.setObject(1, id);
                ps.setString(2, t.correlationId());
                // Colonnes obligatoires de la table : un appel sans session (connexion refusée…) laisse aussi sa trace.
                ps.setString(3, t.sessionId() != null ? t.sessionId() : "");
                ps.setTimestamp(4, Timestamp.from(t.timestamp()));
                ps.setString(5, t.httpMethod());
                ps.setString(6, t.uri() != null ? t.uri() : "");
                ps.setString(7, t.queryString());
                ps.setString(8, t.remoteIp());
                ps.setString(9, t.username());
                ps.setString(10, t.userId());
                ps.setString(11, t.requestHeaders());
                ps.setString(12, t.requestBody());
                ps.setString(13, String.valueOf(t.responseStatus()));
                ps.setString(14, t.responseHeaders());
                ps.setString(15, t.responseBody());
                ps.setLong(16, t.durationMs());
            });

    public static final TableJournal<TransactionMessage> TRANSACTIONS = new TableJournal<>(
            "clickhouse_transactions", "date_comptable",
            "id, compte_code, debit, credit, libelle, date_comptable, section_id",
            t -> Date.valueOf(t.getDateComptable()),
            t -> t.getDateComptable() != null && t.getCompteCode() != null && t.getDebit() != null && t.getCredit() != null,
            (ps, id, t) -> {
                ps.setObject(1, id);
                ps.setString(2, t.getCompteCode());
                ps.setBigDecimal(3, t.getDebit());
                ps.setBigDecimal(4, t.getCredit());
                ps.setString(5, t.getLibelle());
                ps.setDate(6, Date.valueOf(t.getDateComptable()));
                uuid(ps, 7, t.getSectionId());
            });

    public static final TableJournal<MakerCheckerMessageInput> DECISIONS = new TableJournal<>(
            "clickhouse_maker_checker", "date",
            "id, entity_name, entity_pk, payload, date, maker_id, checker_id",
            t -> Timestamp.valueOf(t.timestamp()),
            t -> t.timestamp() != null,
            (ps, id, t) -> {
                ps.setObject(1, id);
                ps.setString(2, t.entityName());
                ps.setString(3, t.entityPk());
                ps.setString(4, t.payload());
                ps.setTimestamp(5, Timestamp.valueOf(t.timestamp()));
                ps.setString(6, t.maker_id());
                ps.setString(7, t.checker_id());
            });

    public static final TableJournal<WorkflowEventMessageInput> CIRCUITS = new TableJournal<>(
            "clickhouse_workflow_events", "timestamp",
            "id, instance_id, metier_code, definition_id, etape_id, tache_id, acteur_id, employe_id, matricule, "
                    + "user_id, username, unite_id, action_type, decision, commentaire, payload, timestamp",
            t -> Timestamp.valueOf(t.timestamp()),
            t -> t.timestamp() != null && t.actionType() != null,
            (ps, id, t) -> {
                ps.setObject(1, id);
                uuid(ps, 2, t.instanceId());
                ps.setString(3, t.metierCode());
                uuid(ps, 4, t.definitionId());
                uuid(ps, 5, t.etapeId());
                uuid(ps, 6, t.tacheId());
                uuid(ps, 7, t.acteurId());
                uuid(ps, 8, t.employeId());
                ps.setString(9, t.matricule());
                ps.setString(10, t.userId());
                ps.setString(11, t.username());
                uuid(ps, 12, t.uniteId());
                ps.setString(13, t.actionType());
                ps.setString(14, t.decision());
                ps.setString(15, t.commentaire());
                ps.setString(16, t.payload());
                ps.setTimestamp(17, Timestamp.valueOf(t.timestamp()));
            });

    private static void uuid(PreparedStatement ps, int rang, UUID valeur) throws SQLException {
        if (valeur != null) {
            ps.setObject(rang, valeur);
        } else {
            ps.setNull(rang, Types.OTHER);
        }
    }

    String insertion() {
        return "INSERT INTO " + nom + " (" + colonnes + ") VALUES (" + "?, ".repeat(colonnes.split(",").length - 1) + "?)";
    }
}
