package com.sodepa.erp.budgetaire.liquidation.application.inputs;

import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Facture à liquider.
 *
 * @param propositionId liquidation proposée par les Achats, dont la facture et le montant sont repris ; nul sinon
 * @param definitive    dernière facture : le reliquat du bon redevient disponible
 * @param imputations   répartition entre les lignes du bon ; nulle pour les prendre dans leur ordre
 * @param pieces        pièces déposées, par type
 */
public record LiquiderInput(UUID engagementId, UUID propositionId, String referenceFacture, LocalDate dateFacture,
                            Long montantFacture, boolean definitive, List<ImputationLigne> imputations,
                            Map<TypePiece, MultipartFile> pieces) {
}
