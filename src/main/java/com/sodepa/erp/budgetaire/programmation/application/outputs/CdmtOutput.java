package com.sodepa.erp.budgetaire.programmation.application.outputs;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * CDMT d'un programme sur trois ans.
 *
 * @param annees     les trois années
 * @param reprisDe   première année du CDMT qui a servi de départ ; nulle sans précédent, ou une fois enregistré
 * @param totaux     un par année ; les montants à saisir comptent pour zéro
 * @param aSaisir    codes des activités dont un montant manque
 * @param aReviser   l'utilisateur peut le modifier et le soumettre
 * @param aValider   l'utilisateur peut le valider ou le renvoyer
 */
public record CdmtOutput(int annee, List<Integer> annees, ProgrammeOutput programme, DossierOutput dossier,
                         Integer reprisDe, List<ActiviteCdmt> activites, List<Long> totaux, List<String> aSaisir,
                         boolean aReviser, boolean aValider) {

    /** @param montants un par année ; nul s'il reste à saisir */
    public record ActiviteCdmt(UUID activiteId, String code, String libelle, List<Long> montants,
                               List<IndicateurTriennal> indicateurs) {
    }

    public record IndicateurTriennal(String libelle, String unite, List<BigDecimal> cibles) {
    }
}
