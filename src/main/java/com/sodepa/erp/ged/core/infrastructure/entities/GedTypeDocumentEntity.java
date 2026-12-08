package com.sodepa.erp.ged.core.infrastructure.entities;

import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
 * Définition paramétrable d'un type de document (missive, note de service, communiqué, marché...).
 */
@Entity
@Table(name = "ged_type_document")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedTypeDocumentEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "code", nullable = false, unique = true, length = 60)
    private String code;

    @Column(name = "libelle", nullable = false, length = 150)
    private String libelle;

    @Column(name = "famille", nullable = false, length = 60)
    private String famille;

    @Column(name = "pattern_chrono", nullable = false, length = 120)
    private String patternChrono;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata_schema", columnDefinition = "jsonb")
    private Map<String, Object> metadataSchema;

    @Column(name = "workflow_def_id")
    private UUID workflowDefId;

    @Enumerated(EnumType.STRING)
    @Column(name = "confidentialite_defaut", nullable = false, length = 30)
    private ConfidentialityLevel confidentialiteDefaut;

    @Column(name = "dua_annees", nullable = false)
    @Builder.Default
    private int duaAnnees = 10;

    @Enumerated(EnumType.STRING)
    @Column(name = "sort_final", nullable = false, length = 40)
    private DocumentRetentionDisposition sortFinal;

    @Column(name = "signature_requise", nullable = false)
    @Builder.Default
    private boolean signatureRequise = false;

    @Column(name = "pdfa_obligatoire", nullable = false)
    @Builder.Default
    private boolean pdfaObligatoire = false;

    @Column(name = "modele_s3_key", length = 500)
    private String modeleS3Key;

    @Column(name = "actif", nullable = false)
    @Builder.Default
    private boolean actif = true;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "modifie_le")
    private Instant modifieLe;
}
