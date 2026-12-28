package com.sodepa.erp.budgetaire.plan.infrastructure.entities;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;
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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Écart constaté à l'import entre le fichier et l'arbre en vigueur, tel que le
 * validateur l'a lu.
 *
 * <p>
 * À la validation, les écarts sont recalculés et comparés à ceux-ci : si
 * l'arbre a bougé entre-temps, le validateur n'approuve pas autre chose que ce
 * qu'il a lu.
 * </p>
 */
@Entity
@Table(name = "budget_plan_version_ecart")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlanVersionEcartEntity {

    @Id
    private UUID id;

    @Column(name = "version_id", nullable = false, updatable = false)
    private UUID versionId;

    /** Ordre du rapport : par type, puis par code. */
    @Column(nullable = false, updatable = false)
    private int rang;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private TypeEcart type;

    @Column(nullable = false, length = 30, updatable = false)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private NiveauProgrammatique niveau;

    @Column(nullable = false, length = 255, updatable = false)
    private String libelle;

    @ElementCollection
    @CollectionTable(name = "budget_plan_version_ecart_champ", joinColumns = @JoinColumn(name = "ecart_id"))
    @OrderColumn(name = "ordre")
    @Builder.Default
    private List<ChampEcart> champs = new ArrayList<>();
}
