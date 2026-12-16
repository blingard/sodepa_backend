package com.sodepa.erp.discussions.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface FichierRepository extends JpaRepository<FichierEntity, UUID> {

    List<FichierEntity> findByMessageIdInOrderByNomAsc(Collection<UUID> messageIds);
}
