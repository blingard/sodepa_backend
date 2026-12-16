package com.sodepa.erp.discussions.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InviteExterneRepository extends JpaRepository<InviteExterneEntity, UUID> {

    Optional<InviteExterneEntity> findByJeton(String jeton);

    List<InviteExterneEntity> findByReunionIdInOrderByNomAscIdAsc(Collection<UUID> reunionIds);
}
