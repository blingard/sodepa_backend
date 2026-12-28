package com.sodepa.erp.budgetaire.paie.application.inputs;

import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Masse salariale d'un mois, telle que les états signés la répartissent.
 *
 * @param reference référence des états de paie signés
 * @param lignes    montant de chaque ligne du budget : salaires, cotisations, impôts, par structure
 * @param document  états de paie signés par le DG
 */
public record EngagerPaieInput(int annee, int mois, String reference, List<ImputationLigne> lignes,
                               MultipartFile document) {
}
