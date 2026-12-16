package com.sodepa.erp.organigramme.infrastructure.repo;

import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `AffectationPosteRepository`.
 */
@Repository
public interface AffectationPosteRepository extends JpaRepository<AffectationPosteEntity, UUID> {

    /** Affectations de l'employé dont c'est le compte. */
    List<AffectationPosteEntity> findByEmployeUtilisateurIdAndStatut(UUID utilisateurId, StatutAffectation statut);

    List<AffectationPosteEntity> findByEmployeIdAndStatut(UUID employeId, StatutAffectation statut);

    List<AffectationPosteEntity> findByEmployeIdInAndStatut(Collection<UUID> employeIds, StatutAffectation statut);

    Optional<AffectationPosteEntity> findFirstByEmployeIdAndTypeAffectationAndStatut(
            UUID employeId, TypeAffectation typeAffectation, StatutAffectation statut);

    List<AffectationPosteEntity> findByPosteIdAndStatut(UUID posteId, StatutAffectation statut);

    List<AffectationPosteEntity> findByPosteId(UUID posteId);

    List<AffectationPosteEntity> findByPosteUniteOrganisationnelleIdAndStatut(UUID uniteId, StatutAffectation statut);

    List<AffectationPosteEntity> findByEmployeUtilisateurId(UUID utilisateurId);

    long countByPosteIdAndStatut(UUID posteId, StatutAffectation statut);
}
