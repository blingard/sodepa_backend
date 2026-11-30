package com.sodepa.erp.budgetaire.parametre.application;

import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Lecture des seuils et paramètres par les autres modules (Achats, Trésorerie,
 * Missions…), à la date de leur opération (RG-BUD-034).
 *
 * <p>
 * C'est la même table que l'écran des paramètres administre : un module ne
 * garde ni copie ni valeur par défaut, faute de quoi la table cesserait
 * d'être unique (F-BUD-028, CT-BUD-10). Aucune habilitation budgétaire n'est
 * exigée : l'appelant a déjà contrôlé celle de son opération.
 * </p>
 */
public interface ParametresEnVigueur {

    /**
     * @return la valeur appliquée à une opération datée de {@code date}
     * @throws com.sodepa.erp.share.erreurs.ConflitMetierException {@code PARAMETRE_SANS_VALEUR}
     *         si aucune valeur n'est encore en vigueur à cette date
     */
    BigDecimal valeur(CodeParametre code, LocalDate date);

    /** La tranche d'achat d'un montant à une date. */
    TrancheAchat trancheAchat(BigDecimal montant, LocalDate date);
}
