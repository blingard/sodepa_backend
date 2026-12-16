package com.sodepa.erp.discussions.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<MessageEntity, UUID> {

    /** Messages de numéro strictement compris entre {@code depuis} et {@code avant}, du plus récent au plus ancien. */
    List<MessageEntity> findByDiscussionIdAndNumeroGreaterThanAndNumeroLessThanOrderByNumeroDesc(
            UUID discussionId, long depuis, long avant, Limit limite);

    @Query("SELECT m FROM MessageEntity m, DiscussionEntity d "
            + "WHERE m.discussionId = d.id AND m.numero = d.dernierNumero AND d.id IN :discussions")
    List<MessageEntity> derniers(@Param("discussions") Collection<UUID> discussions);

    /** Les discussions où ce compte a écrit, même s'il les a quittées. */
    @Query("SELECT DISTINCT m.discussionId FROM MessageEntity m WHERE m.auteurId = :compte")
    List<UUID> discussionsOuAEcrit(@Param("compte") UUID compte);

    interface NonLus {
        UUID getDiscussionId();

        long getNombre();
    }

    @Query("SELECT m.discussionId AS discussionId, COUNT(m) AS nombre FROM MessageEntity m, ParticipantEntity p "
            + "WHERE p.utilisateurId = :compte AND p.discussionId = m.discussionId AND m.numero > p.luJusqua "
            + "AND m.numero > p.visibleDepuis AND m.auteurId <> :compte AND m.supprimeLe IS NULL "
            + "AND m.discussionId IN :discussions GROUP BY m.discussionId")
    List<NonLus> nonLus(@Param("compte") UUID compte, @Param("discussions") Collection<UUID> discussions);
}
