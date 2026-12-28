package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReponseAnalyse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Note technique et financière : la synthèse, une réponse par point, et le document signé. */
public record AnalyserReallocationInput(UUID reallocationId, String synthese, List<ReponseAnalyse> points,
                                        MultipartFile note) {
}
