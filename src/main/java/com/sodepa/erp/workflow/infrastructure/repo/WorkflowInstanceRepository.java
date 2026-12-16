package com.sodepa.erp.workflow.infrastructure.repo;

import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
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
 * Interface Spring Data JPA pour la gestion des instances d'exécution de workflow.
 */
@Repository
public interface WorkflowInstanceRepository extends JpaRepository<WorkflowInstanceEntity, UUID> {

    /**
     * Recherche l'instance de workflow associée à une entité métier spécifique (liaison 1-1 active).
     *
     * @param entityName Nom fonctionnel de l'entité (ex: "ENGAGEMENT_BUDGETAIRE", "BON_COMMANDE").
     * @param entityId   Identifiant technique de l'entité métier.
     * @return Un {@link Optional} contenant l'instance de workflow associée si trouvée.
     */
    Optional<WorkflowInstanceEntity> findByEntityNameAndEntityId(String entityName, String entityId);

    Optional<WorkflowInstanceEntity> findFirstByEntityNameAndEntityIdOrderByDateInitiationDesc(String entityName, String entityId);

    /**
     * Recherche toutes les instances initiées par un collaborateur particulier.
     *
     * @param initiateurId Identifiant unique de l'utilisateur initiateur.
     * @return Liste des instances lancées par cet utilisateur.
     */
    List<WorkflowInstanceEntity> findByInitiateurId(UUID initiateurId);

    /**
     * Récupère une page d'instances filtrées par leur statut d'avancement global (EN_COURS, APPROUVE, REJETE, etc.).
     *
     * @param statut   Le statut recherché.
     * @param pageable Les options de pagination et de tri.
     * @return Une page d'instances correspondantes.
     */
    Page<WorkflowInstanceEntity> findByStatut(StatutWorkflowInstance statut, Pageable pageable);

    /**
     * Récupère une page d'instances filtrées par type d'entité métier ciblée.
     *
     * @param entityName Le type d'entité métier recherché.
     * @param pageable   Les options de pagination et de tri.
     * @return Une page d'instances correspondantes.
     */
    Page<WorkflowInstanceEntity> findByEntityName(String entityName, Pageable pageable);

    List<WorkflowInstanceEntity> findByEntityNameInAndStatutIn(
            java.util.Collection<String> entityNames,
            java.util.Collection<StatutWorkflowInstance> statuts
    );

    Optional<WorkflowInstanceEntity> findFirstByEntityNameInAndEntityIdAndStatutInOrderByDateInitiationDesc(
            java.util.Collection<String> entityNames,
            String entityId,
            java.util.Collection<StatutWorkflowInstance> statuts
    );

    boolean existsByWorkflowDefinitionId(UUID workflowDefinitionId);

    /** Nom d'objet des instances d'essai, lancées depuis l'administration des circuits. */
    String ENTITE_ESSAI = "ESSAI_CIRCUIT";

    /**
     * Périmètre de la supervision des instances. Aucun paramètre n'est nul (un
     * paramètre nul se lie sans type sous PostgreSQL) : un « tous » passe par
     * un drapeau, la période absente par des bornes extrêmes, la recherche vide
     * par le motif {@code %}. Le circuit se désigne par son code, si bien que
     * ses anciennes versions ({@code CODE#v1-…}) restent dans le filtre.
     */
    String SUPERVISION = """
            FROM WorkflowInstanceEntity i
                LEFT JOIN i.workflowDefinition d
                LEFT JOIN i.initiateur ini
                LEFT JOIN i.initiateurEmploye inie
                LEFT JOIN i.uniteOrganisationnelle u
                LEFT JOIN i.etapeCourante e
            WHERE (:tousStatuts = true OR i.statut = :statut)
                AND (:tousDomaines = true OR d.domaine = :domaine)
                AND (:tousCircuits = true OR d.code = :codeCircuit OR d.code LIKE :codeArchive)
                AND (:avecEssais = true OR i.entityName <> 'ESSAI_CIRCUIT')
                AND i.dateInitiation >= :du AND i.dateInitiation < :au
                AND (LOWER(COALESCE(d.intitule, '')) LIKE :recherche
                    OR LOWER(COALESCE(d.code, '')) LIKE :recherche
                    OR LOWER(COALESCE(e.intitule, '')) LIKE :recherche
                    OR LOWER(i.entityId) LIKE :recherche
                    OR LOWER(i.entityName) LIKE :recherche
                    OR LOWER(COALESCE(u.intitule, '')) LIKE :recherche
                    OR LOWER(CONCAT(COALESCE(ini.prenom, ''), ' ', COALESCE(ini.nom, ''))) LIKE :recherche
                    OR LOWER(COALESCE(ini.username, '')) LIKE :recherche
                    OR LOWER(CONCAT(COALESCE(inie.prenom, ''), ' ', COALESCE(inie.nom, ''))) LIKE :recherche)
            """;

    /** Une page d'instances, filtrée. */
    @Query(value = "SELECT i " + SUPERVISION, countQuery = "SELECT COUNT(i) " + SUPERVISION)
    Page<WorkflowInstanceEntity> superviser(
            @Param("tousStatuts") boolean tousStatuts,
            @Param("statut") StatutWorkflowInstance statut,
            @Param("tousDomaines") boolean tousDomaines,
            @Param("domaine") com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine domaine,
            @Param("tousCircuits") boolean tousCircuits,
            @Param("codeCircuit") String codeCircuit,
            @Param("codeArchive") String codeArchive,
            @Param("avecEssais") boolean avecEssais,
            @Param("du") java.time.Instant du,
            @Param("au") java.time.Instant au,
            @Param("recherche") String recherche,
            Pageable pageable);

    /** Instances comptées par statut : {@code [statut, nombre]}. */
    @Query("""
            SELECT i.statut, COUNT(i) FROM WorkflowInstanceEntity i
            WHERE (:avecEssais = true OR i.entityName <> 'ESSAI_CIRCUIT')
            GROUP BY i.statut
            """)
    List<Object[]> compterParStatut(@Param("avecEssais") boolean avecEssais);

    /** Instances ouvertes (en cours ou suspendues) de chaque circuit : {@code [definitionId, nombre]}. */
    @Query("""
            SELECT i.workflowDefinition.id, COUNT(i) FROM WorkflowInstanceEntity i
            WHERE i.workflowDefinition.id IN :definitions
                AND i.statut IN (com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance.EN_COURS,
                    com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance.SUSPENDU)
            GROUP BY i.workflowDefinition.id
            """)
    List<Object[]> compterOuvertesParCircuit(@Param("definitions") java.util.Collection<UUID> definitions);
}
