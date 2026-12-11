package com.sodepa.erp.user.application.inputs;

import com.sodepa.erp.utils.MakerCheckerStatus;

import java.util.UUID;

/**
 * Décision sur une demande de remise de mot de passe provisoire (#224).
 *
 * @param requestId identifiant de la demande, jamais celui du compte
 * @param decision  {@code ACCEPTED} ou {@code REJECTED}
 * @param notes     commentaire, obligatoire en cas de rejet
 */
public record DeciderRemiseMotDePasseInput(UUID requestId, MakerCheckerStatus decision, String notes) {
}
