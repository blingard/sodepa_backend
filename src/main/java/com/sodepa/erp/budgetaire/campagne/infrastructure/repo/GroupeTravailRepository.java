package com.sodepa.erp.budgetaire.campagne.infrastructure.repo;

import com.sodepa.erp.budgetaire.campagne.application.RoleMembre;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.GroupeTravailEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Accès au groupe de travail d'une campagne. */
public interface GroupeTravailRepository extends JpaRepository<GroupeTravailEntity, UUID> {

    Optional<GroupeTravailEntity> findByExerciceId(UUID exerciceId);

    /** Rôle d'un compte dans le groupe en vigueur ; vide tant que la décision n'est pas signée. */
    @Query("select m.role from GroupeTravailEntity g join g.membres m where g.exerciceId = :exerciceId"
            + " and m.utilisateurId = :utilisateurId"
            + " and g.etat = com.sodepa.erp.budgetaire.campagne.application.EtatActe.SIGNE")
    Optional<RoleMembre> role(@Param("exerciceId") UUID exerciceId, @Param("utilisateurId") UUID utilisateurId);

    @Query("select m.utilisateurId from GroupeTravailEntity g join g.membres m where g.exerciceId = :exerciceId"
            + " and g.etat = com.sodepa.erp.budgetaire.campagne.application.EtatActe.SIGNE")
    Set<UUID> membres(@Param("exerciceId") UUID exerciceId);
}
