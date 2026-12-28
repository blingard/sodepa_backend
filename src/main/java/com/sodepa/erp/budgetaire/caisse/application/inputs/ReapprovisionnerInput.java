package com.sodepa.erp.budgetaire.caisse.application.inputs;

import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** @param beneficiaire régisseur qui reçoit les fonds */
public record ReapprovisionnerInput(String reference, String beneficiaire, List<ImputationLigne> imputations,
                                    MultipartFile document) {
}
