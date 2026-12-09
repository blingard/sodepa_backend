package com.sodepa.erp.ged.core.infrastructure.repo;

import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt JPA des versions binaires majeures/mineures d'un document GED.
 */
@Repository
public interface GedDocumentVersionRepository extends JpaRepository<GedDocumentVersionEntity, UUID> {

    List<GedDocumentVersionEntity> findByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(UUID documentId);

    Optional<GedDocumentVersionEntity> findByDocumentIdAndId(UUID documentId, UUID id);

    Optional<GedDocumentVersionEntity> findFirstByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(UUID documentId);

    List<GedDocumentVersionEntity> findBySha256Hash(String sha256Hash);

    long countBySha256Hash(String sha256Hash);

    Optional<GedDocumentVersionEntity> findByCodeVerification(String codeVerification);

    List<GedDocumentVersionEntity> findByStatutOcrIn(java.util.Collection<String> statuts);
}
