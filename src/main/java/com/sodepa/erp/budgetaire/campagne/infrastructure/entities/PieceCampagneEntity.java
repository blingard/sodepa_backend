package com.sodepa.erp.budgetaire.campagne.infrastructure.entities;

import com.sodepa.erp.budgetaire.campagne.application.ObjetPiece;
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

/** Pièce d'une étape, d'une réunion, d'un avant-projet ou d'une annexe, archivée dans la GED. */
@Entity
@Table(name = "budget_campagne_piece")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PieceCampagneEntity {

    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "objet", nullable = false, length = 20, updatable = false)
    private ObjetPiece objet;

    @Column(name = "objet_id", nullable = false, updatable = false)
    private UUID objetId;

    @Column(name = "nom", nullable = false, length = 255, updatable = false)
    private String nom;

    @Column(name = "document_id", nullable = false, updatable = false)
    private UUID documentId;

    @Column(name = "deposee_par", nullable = false, length = 100, updatable = false)
    private String deposeePar;

    @Column(name = "deposee_le", nullable = false, updatable = false)
    private Instant deposeeLe;
}
