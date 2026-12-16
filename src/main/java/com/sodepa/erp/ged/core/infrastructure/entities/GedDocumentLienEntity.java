package com.sodepa.erp.ged.core.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Lien transverse reliant un document GED à une entité métier du projet hôte ou à un autre document.
 */
@Entity
@Table(name = "ged_document_lien", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ged_lien_cible", columnNames = {"document_id", "type_cible", "cible_id", "role_lien"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedDocumentLienEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id", nullable = false)
    private GedDocumentEntity document;

    @Column(name = "type_cible", nullable = false, length = 60)
    private String typeCible;

    @Column(name = "cible_id", nullable = false, length = 120)
    private String cibleId;

    @Column(name = "role_lien", nullable = false, length = 60)
    private String roleLien;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;
}
