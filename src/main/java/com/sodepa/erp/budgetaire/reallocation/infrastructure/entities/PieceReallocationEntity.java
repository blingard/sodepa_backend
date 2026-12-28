package com.sodepa.erp.budgetaire.reallocation.infrastructure.entities;

import com.sodepa.erp.budgetaire.reallocation.application.TypePieceReallocation;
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
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/** Pièce du dossier, archivée dans la GED ; aucune ne se retire. */
@Entity
@Immutable
@Table(name = "budget_reallocation_piece")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PieceReallocationEntity {

    @Id
    private UUID id;

    @Column(name = "reallocation_id", nullable = false, updatable = false)
    private UUID reallocationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30, updatable = false)
    private TypePieceReallocation type;

    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Column(name = "nom", nullable = false, length = 255, updatable = false)
    private String nom;

    @Column(name = "depose_par", nullable = false, length = 100, updatable = false)
    private String deposePar;

    @Column(name = "depose_le", nullable = false, updatable = false)
    private Instant deposeLe;
}
