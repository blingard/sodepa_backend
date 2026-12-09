package com.sodepa.erp.ged.core.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Ligne documentaire d'un bordereau d'élimination SAE conservant la preuve de destruction après purge MinIO.
 */
@Entity
@Table(name = "ged_bordereau_elimination_item", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ged_elim_item_unique", columnNames = {"bordereau_id", "document_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedBordereauEliminationItemEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "bordereau_id", nullable = false)
    private UUID bordereauId;

    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "numero_chrono", nullable = false, length = 120)
    private String numeroChrono;

    @Column(name = "titre", nullable = false, length = 300)
    private String titre;

    @Column(name = "type_document_code", nullable = false, length = 60)
    private String typeDocumentCode;

    @Column(name = "date_fin_dua")
    private LocalDate dateFinDua;

    @Column(name = "sort_final", nullable = false, length = 40)
    private String sortFinal;

    @Column(name = "nb_versions", nullable = false)
    @Builder.Default
    private int nbVersions = 0;

    @Column(name = "taille_octets", nullable = false)
    @Builder.Default
    private long tailleOctets = 0L;

    @Column(name = "sha256_derniere_version", length = 64)
    private String sha256DerniereVersion;

    @Column(name = "purge_effectuee", nullable = false)
    @Builder.Default
    private boolean purgeEffectuee = false;

    @Column(name = "purge_le")
    private Instant purgeLe;
}
