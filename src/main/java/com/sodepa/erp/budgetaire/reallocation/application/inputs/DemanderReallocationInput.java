package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import com.sodepa.erp.budgetaire.reallocation.application.DegreUrgence;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Fiche de demande de réallocation ([PB] III 3 c, étape 1) et ses pièces justificatives. */
public record DemanderReallocationInput(UUID ligneSourceId, UUID ligneCibleId, Long montant, String objet,
                                        String justification, DegreUrgence urgence, String impact, String risques,
                                        List<MultipartFile> pieces) {
}
