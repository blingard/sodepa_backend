package com.sodepa.erp.ged.core.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Compteur séquentiel atomique pour la génération des numéros chronologiques GED/GEC.
 */
@Entity
@Table(name = "ged_chrono_compteur", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ged_chrono_scope", columnNames = {"tenant_id", "type_document_id", "annee", "unite_code"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedChronoCompteurEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "type_document_id", nullable = false)
    private GedTypeDocumentEntity typeDocument;

    @Column(name = "annee", nullable = false)
    private int annee;

    @Column(name = "unite_code", nullable = false, length = 50)
    private String uniteCode;

    @Column(name = "dernier_numero", nullable = false)
    @Builder.Default
    private long dernierNumero = 0L;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private long version = 0L;
}
