package com.sodepa.erp.user.application.inputs;

import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import org.springframework.data.domain.Pageable;

/**
 * Page des comptes demandée, filtrée par nature si {@code nature} est renseignée.
 */
public record PageUsersInput(Pageable pageable, NatureCompte nature) {
}
