package com.sodepa.erp.budgetaire.projet.infrastructure.entities;

import com.sodepa.erp.budgetaire.projet.application.TypeAnnexe;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Plan complété par le Service du Budget (US-BUD-514). */
@Entity
@Table(name = "budget_projet_annexe")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class AnnexeEntity {

    @Id
    private UUID id;

    @Column(name = "projet_id", nullable = false, updatable = false)
    private UUID projetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private TypeAnnexe type;

    @Column(name = "joint_par", length = 100)
    private String jointPar;

    /** Nul tant que le plan n'est pas joint au budget. */
    @Column(name = "joint_le")
    private Instant jointLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @ElementCollection
    @CollectionTable(name = "budget_projet_annexe_ligne", joinColumns = @JoinColumn(name = "annexe_id"))
    @OrderColumn(name = "ordre")
    @Builder.Default
    private List<RangeeAnnexe> rangees = new ArrayList<>();
}
