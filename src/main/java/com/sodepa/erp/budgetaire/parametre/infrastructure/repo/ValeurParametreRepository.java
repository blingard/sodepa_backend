package com.sodepa.erp.budgetaire.parametre.infrastructure.repo;

import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.ValeurParametreEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Valeurs datées des paramètres.
 *
 * <p>
 * La table reste petite (quelques valeurs par paramètre et par an) : les
 * lectures prennent toutes les valeurs non annulées et choisissent en mémoire
 * celle qui s'applique (voir {@code HistoriqueParametres}). Une seule requête,
 * et une règle de résolution testable sans base.
 * </p>
 */
public interface ValeurParametreRepository extends JpaRepository<ValeurParametreEntity, UUID> {

    List<ValeurParametreEntity> findByAnnuleeFalse();

    /** Historique d'un paramètre, valeurs annulées comprises, la plus récente d'abord. */
    List<ValeurParametreEntity> findByCodeOrderByDateEffetDescCreeLeDesc(CodeParametre code);
}
