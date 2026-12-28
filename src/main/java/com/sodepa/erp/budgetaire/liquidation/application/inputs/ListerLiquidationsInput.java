package com.sodepa.erp.budgetaire.liquidation.application.inputs;

import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public record ListerLiquidationsInput(EtatLiquidation etat, UUID engagementId, boolean aPayer, boolean enAttente,
                                     String texte, Pageable pageable) {
}
