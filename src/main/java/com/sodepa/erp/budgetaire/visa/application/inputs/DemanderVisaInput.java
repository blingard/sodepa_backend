package com.sodepa.erp.budgetaire.visa.application.inputs;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.UsageVehicule;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public record DemanderVisaInput(TypeDepense typeDepense, String referencePiece, String objet,
                                UsageVehicule usageVehicule, List<ImputationLigne> imputations,
                                MultipartFile document) {
}
