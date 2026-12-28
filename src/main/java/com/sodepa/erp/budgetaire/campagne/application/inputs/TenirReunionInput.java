package com.sodepa.erp.budgetaire.campagne.application.inputs;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** @param presents membres présents ; les autres sont notés absents */
public record TenirReunionInput(Integer annee, UUID reunionId, List<UUID> presents, String compteRendu, List<MultipartFile> pieces) {
}
