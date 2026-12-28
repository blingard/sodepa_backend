package com.sodepa.erp.budgetaire.projet.infrastructure.repo;

import com.sodepa.erp.budgetaire.projet.application.EtatProjet;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetBudgetEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux projets de budget. */
public interface ProjetBudgetRepository extends JpaRepository<ProjetBudgetEntity, UUID> {

    List<ProjetBudgetEntity> findByExerciceIdOrderByNumeroDesc(UUID exerciceId);

    boolean existsByExerciceIdAndEtatIn(UUID exerciceId, Collection<EtatProjet> etats);

    /** Verrouillé : une ligne ne s'arbitre pas pendant que les débats se closent. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ProjetBudgetEntity p where p.exerciceId = :exerciceId and p.numero = :numero")
    Optional<ProjetBudgetEntity> verrouiller(@Param("exerciceId") UUID exerciceId, @Param("numero") int numero);
}
