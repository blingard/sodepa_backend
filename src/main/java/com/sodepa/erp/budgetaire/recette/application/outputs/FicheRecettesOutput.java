package com.sodepa.erp.budgetaire.recette.application.outputs;

import com.sodepa.erp.budgetaire.commun.Taux;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Fiche mensuelle des recettes (US-BUD-402).
 *
 * @param parNature        totaux par nature, toutes structures du périmètre
 * @param nombreAImputer   encaissements du mois qui attendent une ligne : absents du réalisé
 */
public record FicheRecettesOutput(int annee, int mois, String periode, boolean perimetreGlobal, MontantsRecettes total,
                                  List<NatureRecettes> parNature, List<LigneRecettes> lignes, int nombreAImputer,
                                  long montantAImputer) {

    /** @param taux cumul / prévision, en pourcentage ; nul sans prévision */
    public record MontantsRecettes(long prevision, long duMois, long cumul, BigDecimal taux, boolean auDelaDesPrevisions) {

        public static MontantsRecettes de(long prevision, long duMois, long cumul) {
            return new MontantsRecettes(prevision, duMois, cumul, Taux.precis(cumul, prevision), cumul > prevision);
        }
    }

    public record NatureRecettes(UUID natureId, String code, String libelle, MontantsRecettes montants) {
    }

    public record LigneRecettes(UUID ligneId, String reference, String element, String nature, UUID structureId,
                                String structure, MontantsRecettes montants) {
    }
}
