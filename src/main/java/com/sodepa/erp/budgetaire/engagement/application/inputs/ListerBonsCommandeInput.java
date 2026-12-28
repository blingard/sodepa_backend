package com.sodepa.erp.budgetaire.engagement.application.inputs;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatBonCommande;
import org.springframework.data.domain.Pageable;

public record ListerBonsCommandeInput(EtatBonCommande etat, Pageable pageable) {
}
