package com.sodepa.erp.budgetaire.engagement.application.outputs;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.CircuitSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtapeSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.SupportCommande;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;

import java.util.List;

/** Ce que la procédure impose à une dépense (US-BUD-205). */
public record RegleEngagementOutput(TrancheAchat tranche, String trancheLibelle, SupportCommande support,
                                    String supportLibelle, CircuitSignature circuit, List<EtapeSignature> etapes,
                                    List<PieceExigeeOutput> pieces) {
}
