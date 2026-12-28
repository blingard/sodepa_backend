package com.sodepa.erp.budgetaire.programmation.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Ce que les auteurs du rapport d'évaluation disent d'un programme. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class AnalyseProgramme {

    @Column(name = "programme_id", nullable = false)
    private UUID programmeId;

    @Column(name = "texte", nullable = false, length = 4000)
    private String analyse;

    @Column(name = "redigee_par", nullable = false, length = 100)
    private String redigeePar;

    @Column(name = "redigee_le", nullable = false)
    private Instant redigeeLe;
}
