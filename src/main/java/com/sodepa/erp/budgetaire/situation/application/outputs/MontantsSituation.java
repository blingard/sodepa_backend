package com.sodepa.erp.budgetaire.situation.application.outputs;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Montants d'une ligne ou d'un regroupement, en FCFA (RG-BUD-024).
 *
 * <p>Les dépenses et les recettes ne s'additionnent jamais : chaque
 * regroupement a un jeu de montants pour chacune.</p>
 *
 * @param creditInitial crédit du budget préparé
 * @param creditOuvert  crédit ouvert par la décision exécutoire et les réallocations
 * @param disponible    crédit ouvert − mis de côté − engagé
 * @param resteAPayer   liquidé − payé
 * @param realise       recettes imputées
 * @param tauxEngagement engagé / crédit ouvert, en pourcentage ; {@code null} sans crédit ouvert
 * @param tauxExecution  liquidé / crédit ouvert (dépenses) ou réalisé / crédit ouvert (recettes)
 */
public record MontantsSituation(int nbLignes, long creditInitial, long creditOuvert, long misDeCote, long engage,
                                long liquide, long paye, long realise, long disponible, long resteAPayer,
                                BigDecimal tauxEngagement, BigDecimal tauxExecution) {

    public static final MontantsSituation AUCUN = de(0, 0, 0, 0, 0, 0, 0, 0);

    public static MontantsSituation de(int nbLignes, long creditInitial, long creditOuvert, long misDeCote, long engage,
                                       long liquide, long paye, long realise) {
        return new MontantsSituation(nbLignes, creditInitial, creditOuvert, misDeCote, engage, liquide, paye, realise,
                creditOuvert - misDeCote - engage, liquide - paye, taux(engage, creditOuvert),
                taux(liquide + realise, creditOuvert));
    }

    public MontantsSituation plus(MontantsSituation autre) {
        return de(nbLignes + autre.nbLignes, creditInitial + autre.creditInitial, creditOuvert + autre.creditOuvert,
                misDeCote + autre.misDeCote, engage + autre.engage, liquide + autre.liquide, paye + autre.paye,
                realise + autre.realise);
    }

    /** Pourcentage à une décimale ; {@code null} quand aucun crédit n'est ouvert, un taux n'ayant alors pas de sens. */
    public static BigDecimal taux(long part, long total) {
        return total == 0 ? null
                : BigDecimal.valueOf(part).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
    }
}
