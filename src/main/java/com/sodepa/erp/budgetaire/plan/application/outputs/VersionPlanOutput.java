package com.sodepa.erp.budgetaire.plan.application.outputs;

import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.plan.application.controle.ErreurPlan;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEntity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Version du plan de codification, sans son contenu : l'en-tête, les pièces et
 * les totaux du rapport. Les écarts se lisent par
 * {@code GET /api/budget/plans-codification/{id}/ecarts}, les pièces par
 * {@code GET /api/budget/plans-codification/{id}/documents/{documentId}}.
 *
 * @param id                   identifiant
 * @param numero               ordre d'import
 * @param referenceSignature   référence de l'acte du DG
 * @param dateSignature        date de signature
 * @param dateEffet            date d'effet
 * @param statut               statut à ce jour
 * @param documentSigneId      plan signé, dans la GED
 * @param documentSigneFichier nom du PDF
 * @param fichierImportId      classeur importé, dans la GED
 * @param fichierImportNom     nom du classeur
 * @param totaux               totaux du rapport
 * @param avertissements       avertissements acceptés à la soumission
 * @param soumisPar            auteur de l'import
 * @param soumisLe             date de soumission
 * @param validePar            validateur ; vide tant que la version n'est pas tranchée
 * @param valideLe             date de décision
 * @param motifRejet           motif du rejet
 * @param soumisParNom         prénom et nom de l'auteur, {@code null} s'il est introuvable
 * @param valideParNom         prénom et nom du validateur
 */
public record VersionPlanOutput(
        UUID id,
        Long numero,
        String referenceSignature,
        LocalDate dateSignature,
        LocalDate dateEffet,
        StatutPlanVersion statut,
        UUID documentSigneId,
        String documentSigneFichier,
        UUID fichierImportId,
        String fichierImportNom,
        TotauxPlanOutput totaux,
        List<ErreurPlan> avertissements,
        String soumisPar,
        Instant soumisLe,
        String validePar,
        Instant valideLe,
        String motifRejet,
        String soumisParNom,
        String valideParNom
) {

    public static VersionPlanOutput depuis(PlanVersionEntity v, StatutPlanVersion statut, NomsActeurs noms) {
        return new VersionPlanOutput(v.getId(), v.getNumero(), v.getReferenceSignature(), v.getDateSignature(),
                v.getDateEffet(), statut, v.getDocumentSigneId(), v.getDocumentSigneFichier(), v.getFichierImportId(),
                v.getFichierImportNom(),
                new TotauxPlanOutput(v.getNbCrees(), v.getNbModifies(), v.getNbReactives(), v.getNbRetires(),
                        v.getNbInchanges()),
                v.getAvertissements().stream()
                        .map(a -> new ErreurPlan(a.getOnglet(), a.getLigne(), null, a.getCode(), a.getMessage()))
                        .toList(),
                v.getSoumisPar(), v.getSoumisLe(), v.getValidePar(), v.getValideLe(), v.getMotifRejet(),
                noms.de(v.getSoumisPar()), noms.de(v.getValidePar()));
    }
}
