package com.sodepa.erp.budgetaire.rapport.application.inputs;

import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public record ListerRapportsInput(TypeRapport type, Integer annee, Integer periode, UUID structureId,
                                  Pageable pageable) {
}
