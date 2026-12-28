package com.sodepa.erp.budgetaire.visa.application.outputs;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.application.outputs.ImputationOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.UsageVehicule;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Fiche d'un visa.
 *
 * @param initiateur          fonction qui initie le dossier, pour une réparation de véhicule
 * @param autorisationRequise le DG doit encore autoriser la dépense avant le bon d'engagement
 * @param joursDepuisVisa     ancienneté de la mise de côté, pour la relance
 */
public record VisaOutput(UUID id, String numero, UUID exerciceId, int annee, UUID structureId, String structure,
                         TypeDepense typeDepense, String typeDepenseLibelle, String moduleOrigine,
                         String referencePiece, UUID pieceId, String objet, long montant,
                         List<ImputationOutput> imputations, UsageVehicule usageVehicule, String initiateur,
                         String documentNom, EtatVisa etat, String demandeur, String demandeurNom, Instant demandeLe,
                         String viseParNom, Instant viseLe, Long joursDepuisVisa, boolean autorisationRequise,
                         String autoriseParNom, Instant autoriseLe, String clotureParNom, Instant clotureLe,
                         String motif, UUID engagementId) {
}
