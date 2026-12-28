package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/** Filtres de la liste ; un filtre absent ne restreint rien. */
public record ListerReallocationsInput(UUID exerciceId, UUID structureId, Integer niveau, EtatReallocation etat,
                                       String texte, Pageable pageable) {
}
