package com.sodepa.erp.discussions.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SonRepository extends JpaRepository<SonEntity, UUID> {

    List<SonEntity> findByEnregistrementId(UUID enregistrementId);
}
