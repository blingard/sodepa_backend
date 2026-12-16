package com.sodepa.erp.discussions.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParticipantRepository extends JpaRepository<ParticipantEntity, UUID> {

    List<ParticipantEntity> findByUtilisateurId(UUID utilisateurId);

    List<ParticipantEntity> findByDiscussionIdOrderByDateAjoutAscIdAsc(UUID discussionId);

    List<ParticipantEntity> findByDiscussionIdIn(Collection<UUID> discussionIds);

    Optional<ParticipantEntity> findByDiscussionIdAndUtilisateurId(UUID discussionId, UUID utilisateurId);

    /** Ajoute le participant, sans effet s'il l'est déjà. */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO discussions_participants "
            + "(id, discussion_id, utilisateur_id, gestionnaire, visible_depuis, lu_jusqua, date_ajout) "
            + "VALUES (:id, :discussion, :compte, false, :visibleDepuis, :luJusqua, :date) ON CONFLICT DO NOTHING")
    void ajouterSiAbsent(@Param("id") UUID id, @Param("discussion") UUID discussion, @Param("compte") UUID compte,
                         @Param("visibleDepuis") long visibleDepuis, @Param("luJusqua") long luJusqua,
                         @Param("date") Instant date);

    /** Avance la lecture, sans jamais revenir en arrière. */
    @Modifying
    @Query("UPDATE ParticipantEntity p SET p.luJusqua = :numero "
            + "WHERE p.discussionId = :discussion AND p.utilisateurId = :compte AND p.luJusqua < :numero")
    int avancerLecture(@Param("discussion") UUID discussion, @Param("compte") UUID compte, @Param("numero") long numero);
}
