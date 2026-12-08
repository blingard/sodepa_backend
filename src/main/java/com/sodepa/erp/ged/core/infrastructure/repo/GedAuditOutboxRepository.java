package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditOutboxEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Dépôt JPA du tampon Outbox pour la réplication asynchrone vers ClickHouse.
 */
@Repository
public interface GedAuditOutboxRepository extends JpaRepository<GedAuditOutboxEntity, UUID> {

    List<GedAuditOutboxEntity> findBySyncedFalseAndRetryCountLessThanOrderByCreatedAtAsc(int maxRetries, Pageable pageable);

    long countBySyncedFalse();
}
