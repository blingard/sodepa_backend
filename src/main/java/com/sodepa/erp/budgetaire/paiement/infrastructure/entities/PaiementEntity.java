package com.sodepa.erp.budgetaire.paiement.infrastructure.entities;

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
import java.time.LocalDate;
import java.util.UUID;

/** Paiement fait par la Trésorerie et constaté par le budget, qui ne paie jamais lui-même (F-BUD-034). */
@Entity
@Table(name = "budget_paiement")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PaiementEntity {

    @Id
    private UUID id;

    /** Clé donnée par la Trésorerie : un paiement renvoyé ne compte qu'une fois. */
    @Column(name = "cle", nullable = false, length = 150, updatable = false)
    private String cle;

    @Column(name = "engagement_id", nullable = false, updatable = false)
    private UUID engagementId;

    @Column(name = "montant", nullable = false, updatable = false)
    private Long montant;

    @Column(name = "date_paiement", nullable = false, updatable = false)
    private LocalDate datePaiement;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 20, updatable = false)
    private ModePaiement mode;

    @Column(name = "reference", nullable = false, length = 100, updatable = false)
    private String reference;

    @Column(name = "constate_par", nullable = false, length = 100, updatable = false)
    private String constatePar;

    @Column(name = "constate_le", nullable = false, updatable = false)
    private Instant constateLe;
}
