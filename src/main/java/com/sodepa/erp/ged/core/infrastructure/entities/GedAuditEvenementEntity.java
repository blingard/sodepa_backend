package com.sodepa.erp.ged.core.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Journal d'audit probant PostgreSQL avec chaînage cryptographique SHA-256.
 */
@Entity
@Table(name = "ged_audit_evenement")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedAuditEvenementEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "action", nullable = false, length = 60)
    private String action;

    @Column(name = "acteur_id", nullable = false, length = 64)
    private String acteurId;

    @Column(name = "adresse_ip", length = 64)
    private String adresseIp;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details", columnDefinition = "jsonb")
    private Map<String, Object> details;

    @Column(name = "hash_chainage", nullable = false, length = 64)
    private String hashChainage;

    @Column(name = "horodatage", nullable = false)
    private Instant horodatage;
}
