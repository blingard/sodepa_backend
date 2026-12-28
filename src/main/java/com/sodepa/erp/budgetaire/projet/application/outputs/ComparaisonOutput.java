package com.sodepa.erp.budgetaire.projet.application.outputs;

import com.sodepa.erp.budgetaire.commun.Taux;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.utils.PageRecord;

import java.math.BigDecimal;
import java.util.List;

/**
 * Deux versions d'un budget, ligne par ligne et par regroupement (US-BUD-513).
 *
 * @param modifiees lignes dont le montant change
 */
public record ComparaisonOutput(VersionBudgetaireOutput de, VersionBudgetaireOutput a, EcartVersions depenses, EcartVersions recettes,
                                List<EcartVersions> programmes, List<EcartVersions> structures, List<EcartVersions> sections, int modifiees,
                                PageRecord<LigneComparee> lignes) {

    /** @param taux écart rapporté au premier montant, en pourcentage ; nul si celui-ci est nul */
    public record EcartVersions(String code, String libelle, long avant, long apres, long ecart, BigDecimal taux) {

        public static EcartVersions de(String code, String libelle, long avant, long apres) {
            return new EcartVersions(code, libelle, avant, apres, apres - avant, Taux.precis(apres - avant, avant));
        }
    }

    public record LigneComparee(String reference, String libelle, String structure, SensBudgetaire sens, long avant,
                                long apres, long ecart, BigDecimal taux) {
    }
}
