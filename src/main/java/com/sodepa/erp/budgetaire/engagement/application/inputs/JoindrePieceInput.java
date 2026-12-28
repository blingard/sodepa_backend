package com.sodepa.erp.budgetaire.engagement.application.inputs;

import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

public record JoindrePieceInput(UUID engagementId, TypePiece type, MultipartFile document) {
}
