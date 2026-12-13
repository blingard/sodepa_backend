package com.sodepa.erp.budgetaire.plan.infrastructure.entities;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.IndicateurElement;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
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
 * Élément de l'instantané d'une version du plan, tel que le fichier le décrivait.
 *
 * <p>
 * Le parent est gardé par son <strong>code</strong>, pas par l'identifiant de
 * l'élément vivant : l'instantané doit se relire tel quel, même après des
 * retraits et des créations (conception, D1). Le login du responsable est gardé
 * avec son identifiant pour la même raison.
 * </p>
 */
@Entity
@Table(name = "budget_plan_version_element")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlanVersionElementEntity {

    @Id
    private UUID id;

    @Column(name = "version_id", nullable = false, updatable = false)
    private UUID versionId;

    @Column(nullable = false, length = 30, updatable = false)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private NiveauProgrammatique niveau;

    @Column(name = "code_parent", length = 30, updatable = false)
    private String codeParent;

    @Column(nullable = false, length = 255, updatable = false)
    private String libelle;

    @Column(length = 1000, updatable = false)
    private String description;

    @Column(name = "responsable_id", updatable = false)
    private UUID responsableId;

    @Column(name = "responsable_login", length = 100, updatable = false)
    private String responsableLogin;

    /** Ligne du classeur importé, pour renvoyer l'utilisateur à sa source. */
    @Column(name = "ligne_fichier", updatable = false)
    private Integer ligneFichier;

    @ElementCollection
    @CollectionTable(name = "budget_plan_version_indicateur",
            joinColumns = @JoinColumn(name = "version_element_id"))
    @OrderColumn(name = "ordre")
    @Builder.Default
    private List<IndicateurElement> indicateurs = new ArrayList<>();
}
