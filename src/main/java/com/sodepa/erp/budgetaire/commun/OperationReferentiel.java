package com.sodepa.erp.budgetaire.commun;

import com.sodepa.erp.utils.MakerCheckerOperationType;

/**
 * Opération demandée sur un référentiel budgétaire (nomenclature, structures…).
 *
 * <p>
 * Le maker-checker ne connaît que quatre types d'opération ; la réactivation
 * n'en a pas. L'opération exacte voyage donc dans la charge utile, et le type
 * maker-checker n'en est que le reflet, pour les écrans et l'audit.
 * </p>
 */
public enum OperationReferentiel {

    CREER(MakerCheckerOperationType.CREATE),
    MODIFIER(MakerCheckerOperationType.UPDATE),
    DESACTIVER(MakerCheckerOperationType.DELETE),
    REACTIVER(MakerCheckerOperationType.UPDATE),
    /** Nouvelle valeur datée d'un seuil ou paramètre (US-BUD-112). */
    PROGRAMMER(MakerCheckerOperationType.UPDATE),
    /** Annulation d'une valeur de paramètre pas encore en vigueur (US-BUD-112). */
    ANNULER(MakerCheckerOperationType.DELETE),
    /** Suppression d'une ligne budgétaire d'un exercice en préparation (US-BUD-109). */
    SUPPRIMER(MakerCheckerOperationType.DELETE),
    /** Approbation du budget d'un exercice par le Conseil d'Administration (US-BUD-102). */
    APPROUVER(MakerCheckerOperationType.UPDATE),
    /** Import d'une version signée du plan de codification (US-BUD-106). */
    IMPORTER(MakerCheckerOperationType.CREATE);

    private final MakerCheckerOperationType typeMakerChecker;

    OperationReferentiel(MakerCheckerOperationType typeMakerChecker) {
        this.typeMakerChecker = typeMakerChecker;
    }

    public MakerCheckerOperationType typeMakerChecker() {
        return typeMakerChecker;
    }
}
