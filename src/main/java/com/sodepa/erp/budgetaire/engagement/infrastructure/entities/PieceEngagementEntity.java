package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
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

import java.time.Instant;
import java.util.UUID;

/** Pièce jointe à un bon d'engagement, dans la GED. */
@Entity
@Table(name = "budget_engagement_piece")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PieceEngagementEntity {

    @Id
    private UUID id;

    @Column(name = "engagement_id", nullable = false, updatable = false)
    private UUID engagementId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 40, updatable = false)
    private TypePiece type;

    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Column(name = "nom", nullable = false, length = 255, updatable = false)
    private String nom;

    /** Liquidation que la pièce justifie ; nulle pour une pièce de l'engagement. */
    @Column(name = "liquidation_id")
    private UUID liquidationId;

    @Column(name = "depose_par", nullable = false, length = 100, updatable = false)
    private String deposePar;

    @Column(name = "depose_le", nullable = false, updatable = false)
    private Instant deposeLe;
}
