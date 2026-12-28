package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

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

/** Point de contrôle d'un bon, coché avant la transmission à la signature. */
@Entity
@Table(name = "budget_engagement_controle")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ControleEngagementEntity {

    @Id
    private UUID id;

    @Column(name = "engagement_id", nullable = false, updatable = false)
    private UUID engagementId;

    @Column(name = "point_id", nullable = false, updatable = false)
    private UUID pointId;

    @Column(name = "rang", nullable = false, updatable = false)
    private Integer rang;

    /** Libellé au moment de l'établissement. */
    @Column(name = "libelle", nullable = false, length = 255, updatable = false)
    private String libelle;

    /** Nul tant que le point n'est pas coché. */
    @Column(name = "controle_par", length = 100)
    private String controlePar;

    @Column(name = "controle_le")
    private Instant controleLe;
}
