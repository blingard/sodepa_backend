package com.sodepa.erp.budgetaire.reallocation.infrastructure.entities;

import com.sodepa.erp.budgetaire.reallocation.application.PointAnalyse;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** Réponse de l'analyse à un point de la note ; une observation dit pourquoi il n'est pas satisfait. */
@Embeddable
public record ReponseAnalyse(@Enumerated(EnumType.STRING) @Column(name = "point", nullable = false, length = 30) PointAnalyse point,
                             @Column(name = "satisfait", nullable = false) boolean satisfait,
                             @Column(name = "observation", length = 1000) String observation) {
}
