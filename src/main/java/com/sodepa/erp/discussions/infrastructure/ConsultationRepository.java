package com.sodepa.erp.discussions.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ConsultationRepository extends JpaRepository<ConsultationEntity, UUID> {

    List<ConsultationEntity> findTop200ByOrderByDateOuvertureDesc();
}
