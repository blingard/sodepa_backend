package com.sodepa.erp.budgetaire.plan.application.inputs;

import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/**
 * Écarts conservés d'une version, éventuellement d'un seul type.
 *
 * @param versionId version
 * @param type      type d'écart ; tous si {@code null}
 * @param pageable  page demandée
 */
public record EcartsPlanInput(UUID versionId, TypeEcart type, Pageable pageable) {
}
