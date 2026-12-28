package com.sodepa.erp.budgetaire.engagement.application.inputs;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * Bon d'engagement à établir.
 *
 * @param visaId          visa que le bon consomme ; nul pour une dépense sans visa préalable. Son type, sa
 *                        référence et, à défaut, son objet viennent alors du visa
 * @param montantContrat  montant total d'un marché ; nul s'il tient dans l'exercice
 * @param reprises        parts du marché à engager sur les exercices suivants
 * @param propositionId  dépense attribuée par un autre module ; son montant, sa ligne et son fournisseur s'imposent
 * @param repriseId      part d'un marché antérieur que ce bon engage
 * @param document        pièce d'origine, obligatoire sans visa
 */
public record EtablirEngagementInput(UUID visaId, TypeDepense typeDepense, String referencePiece, String objet,
                                     String beneficiaire, UUID fournisseurId, List<ImputationLigne> imputations,
                                     Long montantContrat, List<RepriseInput> reprises, UUID repriseId,
                                     UUID propositionId, MultipartFile document) {
}
