package com.sodepa.erp.organigramme.infrastructure.repo;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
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

    /** Affectations en cours du même employé sur le même poste : [id, matricule — poste, depuis le …]. */
    @Query(value = "SELECT CAST(a.id AS varchar), e.matricule || ' — ' || p.code_poste || ', depuis le '"
            + " || to_char(a.date_debut, 'DD/MM/YYYY') FROM affectations_postes a"
            + " JOIN rh_employes e ON e.id = a.employe_id JOIN postes p ON p.id = a.poste_id"
            + " WHERE a.statut = 'ACTIF' AND CAST(a.employe_id AS varchar) || '|' || CAST(a.poste_id AS varchar) = :cle",
            nativeQuery = true)
    List<Object[]> enCoursSurLeMemePoste(@Param("cle") String cle);
}
