package com.sodepa.erp.budgetaire.anomalie.application.inputs;

import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.EtatAnomalie;
import org.springframework.data.domain.Pageable;

public record ListerAnomaliesInput(EtatAnomalie etat, Pageable pageable) {
}
