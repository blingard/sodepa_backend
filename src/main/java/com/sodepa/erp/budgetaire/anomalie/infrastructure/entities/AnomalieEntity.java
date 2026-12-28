package com.sodepa.erp.budgetaire.anomalie.infrastructure.entities;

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

/** * Échange avec un autre module que le budget n'a pas pu suivre, à régulariser
 * par le chef du budget. L'autre module, lui, n'a pas été bloqué (RG-BUD-039). */
@Entity
@Table(name = "budget_anomalie")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class AnomalieEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 40, updatable = false)
    private TypeAnomalie type;

    @Column(name = "reference", nullable = false, length = 150, updatable = false)
    private String reference;

    @Column(name = "message", nullable = false, length = 1000)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatAnomalie etat;

    @Column(name = "signalee_le", nullable = false)
    private Instant signaleeLe;

    /** Un module qui réessaie ne remplit pas la liste. */
    @Column(name = "occurrences", nullable = false)
    private Integer occurrences;

    @Column(name = "traitee_par", length = 100)
    private String traiteePar;

    @Column(name = "traitee_le")
    private Instant traiteeLe;

    @Column(name = "commentaire", length = 1000)
    private String commentaire;
}
