package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import com.sodepa.erp.budgetaire.reallocation.application.SensAvis;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Avis motivé du comité, enregistré par son secrétaire ; le procès-verbal est facultatif. */
public record DonnerAvisInput(UUID reallocationId, LocalDate seanceLe, List<String> membres, SensAvis sens,
                              String opportunite, String regularite, String soutenabilite, String priorite,
                              String financement, MultipartFile procesVerbal) {
}
