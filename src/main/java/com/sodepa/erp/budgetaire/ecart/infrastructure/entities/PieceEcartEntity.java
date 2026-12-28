package com.sodepa.erp.budgetaire.ecart.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Justificatif d'un écart, archivé dans la GED. */
@Entity
@Table(name = "budget_ecart_piece")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PieceEcartEntity {

    @Id
    private UUID id;

    @Column(name = "explication_id", nullable = false, updatable = false)
    private UUID explicationId;

    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Column(name = "nom", nullable = false, length = 255, updatable = false)
    private String nom;

    @Column(name = "depose_par", nullable = false, length = 100, updatable = false)
    private String deposePar;

    @Column(name = "depose_le", nullable = false, updatable = false)
    private Instant deposeLe;
}
