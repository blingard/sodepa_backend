package com.sodepa.erp.share;

import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour les demandes Maker-Checker et leur synchronisation avec le moteur de workflow.
 */
@Repository
public interface MakerCheckerRequestJpaRepo extends JpaRepository<MakerCheckerRequestEntity, UUID> {

    Page<MakerCheckerRequestEntity> findAllByStatus(MakerCheckerStatus status, Pageable pageable);

    Page<MakerCheckerRequestEntity> findAllByEntityName(MakerCheckerEntityName entityName, Pageable pageable);

    Page<MakerCheckerRequestEntity> findAllByEntityNameAndStatus(
            MakerCheckerEntityName entityName, MakerCheckerStatus status, Pageable pageable);

    /**
     * Demandes qu'un acteur donné peut trancher : celles qu'il n'a pas soumises.
     *
     * <p>La séparation maker-checker est vérifiée à la décision ; l'appliquer
     * dès la liste évite de proposer une action vouée au refus.</p>
     */
    Page<MakerCheckerRequestEntity> findAllByEntityNameAndStatusAndMakerIdNot(
            MakerCheckerEntityName entityName, MakerCheckerStatus status,
            String makerId, Pageable pageable);

    Optional<MakerCheckerRequestEntity> findByEntityPkAndEntityName(String entityPk, MakerCheckerEntityName entityName);

    Optional<MakerCheckerRequestEntity> findByWorkflowInstanceId(UUID workflowInstanceId);

    /** Demandes d'un type et d'un statut portant sur l'une de ces clés. */
    List<MakerCheckerRequestEntity> findByEntityNameAndStatusAndEntityPkIn(
            MakerCheckerEntityName entityName, MakerCheckerStatus status, java.util.Collection<String> entityPks);

    List<MakerCheckerRequestEntity> findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
            String entityPk, MakerCheckerEntityName entityName, MakerCheckerStatus status);

    /**
     * Demandes de création de ce type, encore en attente, qui portent cette
     * clé de doublon : [identifiant, circuit]. Sans ce contrôle, deux demandes
     * pour la même chose partaient en validation chacune de leur côté. Une
     * opération sous circuit qui crée une entité compte aussi : elle nomme le
     * type créé dans sa charge ({@code creation}).
     */
    @Query(value = "SELECT CAST(id AS varchar), CAST(workflow_instance_id AS varchar) FROM maker_checker_requests"
            + " WHERE status = 'PENDING' AND cle_doublon = :cle"
            + " AND ((entity_name = :type AND checker_operation_type = 'CREATE')"
            + " OR (entity_name = 'OPERATION' AND applied_patch ->> 'creation' = :type))", nativeQuery = true)
    List<Object[]> creationsEnAttenteAvecCle(@Param("type") String type, @Param("cle") String cle);

    /**
     * Attend la fin des créations en cours qui portent la même clé, jusqu'à la
     * fin de la transaction. Sans cela, un double clic soumettait deux fois la
     * même création : aucune des deux ne voyait l'autre.
     */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(:cle, 0))) AS tour", nativeQuery = true)
    Integer attendreSonTour(@Param("cle") String cle);
}
