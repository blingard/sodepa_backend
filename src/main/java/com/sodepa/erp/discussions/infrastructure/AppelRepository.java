package com.sodepa.erp.discussions.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppelRepository extends JpaRepository<AppelEntity, UUID> {

    Optional<AppelEntity> findByDiscussionIdAndFinIsNull(UUID discussionId);

    List<AppelEntity> findByDiscussionIdInAndFinIsNullOrderByDebutDesc(Collection<UUID> discussionIds);

    List<AppelEntity> findByFinIsNullAndDebutBefore(Instant limite);
}
