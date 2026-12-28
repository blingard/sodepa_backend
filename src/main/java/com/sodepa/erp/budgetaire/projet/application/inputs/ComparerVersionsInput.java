package com.sodepa.erp.budgetaire.projet.application.inputs;

import org.springframework.data.domain.Pageable;

/** @param de clé de la version de départ */
public record ComparerVersionsInput(Integer annee, String de, String a, boolean modifiees, Pageable pageable) {
}
