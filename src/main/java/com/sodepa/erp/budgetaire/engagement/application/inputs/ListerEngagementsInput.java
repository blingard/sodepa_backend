package com.sodepa.erp.budgetaire.engagement.application.inputs;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public record ListerEngagementsInput(UUID exerciceId, UUID structureId, TypeDepense typeDepense, EtatEngagement etat,
                                     String texte, Pageable pageable) {
}
