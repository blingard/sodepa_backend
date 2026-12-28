package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import com.sodepa.erp.budgetaire.reallocation.application.CritereClassement;

import java.math.BigDecimal;
import java.util.List;

/**
 * Pourquoi une demande a ce niveau.
 *
 * @param taux         part du crédit initial de la ligne source, cumul compris ; nul si ce crédit est nul
 * @param dejaRealloue ce que la ligne source cédait déjà, ou devait céder
 */
public record ClassementOutput(int niveau, String niveauLibelle, BigDecimal taux, BigDecimal seuil, long dejaRealloue,
                               List<CritereOutput> criteres) {

    /** Critère rempli par la demande, et le niveau qu'il donne. */
    public record CritereOutput(CritereClassement critere, String libelle) {
    }
}
