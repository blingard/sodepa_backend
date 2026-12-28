package com.sodepa.erp.budgetaire.reallocation.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/**
 * Budget rectifié d'un exercice : son état juste après une réallocation
 * (RG-BUD-033).
 *
 * <p>
 * La version ne recopie pas les crédits des lignes : le journal est immuable,
 * et la somme de ses mouvements de crédit jusqu'à {@code operationId} les
 * redonne. Aucune version n'en écrase donc une autre, ni la version initiale.
 * </p>
 */
@Entity
@Immutable
@Table(name = "budget_version_rectifiee")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VersionRectifieeEntity {

    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    /** 1 pour le premier budget rectifié ; le budget initial, ouvert par la décision exécutoire, est la version 0. */
    @Column(name = "rang", nullable = false, updatable = false)
    private Integer rang;

    @Column(name = "reallocation_id", nullable = false, updatable = false)
    private UUID reallocationId;

    /** Dernière opération comprise dans cette version. */
    @Column(name = "operation_id", nullable = false, updatable = false)
    private UUID operationId;

    @Column(name = "etablie_le", nullable = false, updatable = false)
    private Instant etablieLe;

    @Column(name = "etablie_par", nullable = false, length = 100, updatable = false)
    private String etabliePar;
}
