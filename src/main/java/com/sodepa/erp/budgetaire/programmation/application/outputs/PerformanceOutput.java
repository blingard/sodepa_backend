package com.sodepa.erp.budgetaire.programmation.application.outputs;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Projet de performance d'un programme pour l'année préparée.
 *
 * @param cdmtValide    le CDMT du programme est validé : le projet peut se saisir
 * @param sansCible     codes des activités sans indicateur doté d'une cible ; elles empêchent la soumission
 * @param aRediger      l'utilisateur peut le modifier et le soumettre
 * @param aValider      l'utilisateur peut le valider ou le renvoyer
 */
public record PerformanceOutput(int annee, ProgrammeOutput programme, DossierOutput dossier, boolean cdmtValide,
                                String strategie, String objectifs, String moyens,
                                List<ActivitePerformance> activites, List<String> sansCible, boolean aRediger,
                                boolean aValider) {

    /** @param montant celui du CDMT pour l'année */
    public record ActivitePerformance(UUID activiteId, String code, String libelle, long montant,
                                      List<IndicateurAnnuel> indicateurs) {
    }

    public record IndicateurAnnuel(String libelle, String unite, BigDecimal cible) {
    }
}
