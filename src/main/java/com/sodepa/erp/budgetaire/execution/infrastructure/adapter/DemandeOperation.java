package com.sodepa.erp.budgetaire.execution.infrastructure.adapter;

import com.sodepa.erp.budgetaire.execution.application.inputs.CorrectionInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.DesengagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiberationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiquidationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PaiementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Ce que l'appelant demande au budget, quel que soit le type d'opération.
 *
 * @param cleOrigine        clé du visa consommé ou libéré, de l'engagement réduit, liquidé ou
 *                          payé, ou de l'opération corrigée
 * @param definitive        liquidation définitive : le reliquat de l'engagement est rendu
 * @param depassementPermis la paie : une ligne insuffisante alerte sans bloquer (RG-BUD-027)
 * @param resteReporte      paiement d'une dette que le DG a reportée à la clôture : seul mouvement
 *                          qu'un exercice clos accepte encore (US-BUD-407)
 */
public record DemandeOperation(TypeOperation type, String cle, PieceOrigine piece, LocalDate date, String cleOrigine,
                               String motif, List<Imputation> imputations, boolean definitive,
                               boolean depassementPermis, boolean resteReporte) {

    private static DemandeOperation de(TypeOperation type, String cle, PieceOrigine piece, LocalDate date,
                                       String cleOrigine, String motif, List<Imputation> imputations) {
        return new DemandeOperation(type, cle, piece, date, cleOrigine, facultatif(motif),
                imputations == null ? List.of() : imputations, false, false, false);
    }

    public static DemandeOperation ouverture(OperationInput o) {
        return de(TypeOperation.OUVERTURE, o.cle(), o.piece(), o.dateOperation(), null, null, o.imputations());
    }

    public static DemandeOperation miseDeCote(OperationInput o) {
        return de(TypeOperation.MISE_DE_COTE, o.cle(), o.piece(), o.dateOperation(), null, null, o.imputations());
    }

    public static DemandeOperation liberation(LiberationInput o) {
        return de(TypeOperation.LIBERATION, o.cle(), o.piece(), o.dateOperation(), o.cleVisa(), null, null);
    }

    public static DemandeOperation engagement(EngagementInput o) {
        DemandeOperation d = de(TypeOperation.ENGAGEMENT, o.cle(), o.piece(), o.dateOperation(),
                facultatif(o.cleVisa()), null, o.imputations());
        return new DemandeOperation(d.type, d.cle, d.piece, d.date, d.cleOrigine, d.motif, d.imputations, false,
                o.depassementPermis(), false);
    }

    public static DemandeOperation desengagement(DesengagementInput o) {
        return de(TypeOperation.DESENGAGEMENT, o.cle(), o.piece(), o.dateOperation(), o.cleEngagement(), null,
                o.imputations());
    }

    public static DemandeOperation liquidation(LiquidationInput o) {
        DemandeOperation d = de(TypeOperation.LIQUIDATION, o.cle(), o.piece(), o.dateOperation(), o.cleEngagement(),
                null, o.imputations());
        return new DemandeOperation(d.type, d.cle, d.piece, d.date, d.cleOrigine, d.motif, d.imputations,
                o.definitive(), false, false);
    }

    public static DemandeOperation paiement(PaiementInput o) {
        return de(TypeOperation.PAIEMENT, o.cle(), o.piece(), o.dateOperation(), o.cleEngagement(), null,
                o.imputations());
    }

    /** Paiement d'un reste à payer reporté : la dette est de l'exercice clos, son crédit déjà consommé. */
    public static DemandeOperation paiementReporte(PaiementInput o) {
        DemandeOperation d = paiement(o);
        return new DemandeOperation(d.type, d.cle, d.piece, d.date, d.cleOrigine, d.motif, d.imputations, false, false,
                true);
    }

    /** Justification d'une caisse : mêmes données qu'un paiement, sur les lignes des dépenses réelles. */
    public static DemandeOperation justification(PaiementInput o) {
        return de(TypeOperation.JUSTIFICATION, o.cle(), o.piece(), o.dateOperation(), o.cleEngagement(), null,
                o.imputations());
    }

    public static DemandeOperation recette(OperationInput o) {
        return de(TypeOperation.RECETTE, o.cle(), o.piece(), o.dateOperation(), null, null, o.imputations());
    }

    /** Réallocation : la première ligne cède le montant, la seconde le reçoit. */
    public static DemandeOperation reallocation(String cle, PieceOrigine piece, UUID source, UUID cible, long montant) {
        return de(TypeOperation.REALLOCATION, cle, piece, null, null, null,
                List.of(new Imputation(source, montant), new Imputation(cible, montant)));
    }

    public static DemandeOperation correction(CorrectionInput o) {
        return de(TypeOperation.CORRECTION, o.cle(), o.piece(), o.dateOperation(), o.cleOperationCorrigee(),
                o.motif(), null);
    }

    private static String facultatif(String texte) {
        return texte == null || texte.isBlank() ? null : texte.strip();
    }
}
