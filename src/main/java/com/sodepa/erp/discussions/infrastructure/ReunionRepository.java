package com.sodepa.erp.discussions.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ReunionRepository extends JpaRepository<ReunionEntity, UUID> {

    /** Les réunions de cette personne qui touchent cette période, la plus proche d'abord. */
    @Query("SELECT r FROM ReunionEntity r WHERE r.debut < :au AND r.fin > :du AND r.discussionId IN "
            + "(SELECT p.discussionId FROM ParticipantEntity p WHERE p.utilisateurId = :compte) "
            + "ORDER BY r.debut, r.discussionId")
    List<ReunionEntity> duCompte(@Param("compte") UUID compte, @Param("du") Instant du, @Param("au") Instant au);

    List<ReunionEntity> findByAnnuleeLeIsNullAndRappelLeIsNullAndDebutBetween(Instant apres, Instant avant);

    boolean existsByDiscussionIdAndAnnuleeLeIsNotNull(UUID discussionId);

    boolean existsByDiscussionIdAndOrganisateurId(UUID discussionId, UUID organisateurId);
}
