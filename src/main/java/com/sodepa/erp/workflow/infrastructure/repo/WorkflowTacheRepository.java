package com.sodepa.erp.workflow.infrastructure.repo;

import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowTaskEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Interface Spring Data JPA pour le requêtage et la manipulation des tâches de workflow assignées aux utilisateurs.
 */
@Repository
public interface WorkflowTacheRepository extends JpaRepository<WorkflowTaskEntity, UUID> {

    /**
     * Recherche l'ensemble des tâches rattachées à une instance de workflow spécifique.
     *
     * @param workflowInstanceId Identifiant de l'instance d'exécution.
     * @return Liste de toutes les tâches (historiques et courantes) de l'instance.
     */
    List<WorkflowTaskEntity> findByWorkflowInstanceId(UUID workflowInstanceId);

    /**
     * Recherche les tâches d'une instance filtrées par leur statut d'avancement (ex: EN_ATTENTE).
     *
     * @param workflowInstanceId Identifiant de l'instance d'exécution.
     * @param statut             Le statut recherché pour les tâches.
     * @return Liste des tâches correspondantes.
     */
    List<WorkflowTaskEntity> findByWorkflowInstanceIdAndStatut(UUID workflowInstanceId, StatutWorkflowTache statut);

    /**
     * Recherche toutes les tâches associées à une étape précise d'une instance de workflow.
     * Utilisé pour évaluer la complétion parallèle des tâches de l'étape.
     *
     * @param workflowInstanceId Identifiant de l'instance.
     * @param etapeDefinitionId  Identifiant de l'étape concernée.
     * @return Liste des tâches de l'étape.
     */
    List<WorkflowTaskEntity> findByWorkflowInstanceIdAndEtapeDefinitionId(UUID workflowInstanceId, UUID etapeDefinitionId);

    /**
     * Recherche avec pagination les tâches assignées à un utilisateur donné filtrées par statut
     * (alimente l'écran "Mes Tâches de validation" / corbeille de tâches de l'agent).
     *
     * @param assigneAId Identifiant de l'agent connecté.
     * @param statut     Statut des tâches recherchées (par défaut EN_ATTENTE).
     * @param pageable   Options de pagination et de tri.
     * @return Une page de tâches pour l'utilisateur.
     */
    @org.springframework.data.jpa.repository.Query(
            value = "SELECT t FROM WorkflowTaskEntity t WHERE t.assigneUser.id = :assigneAId AND t.statut = :statut",
            countQuery = "SELECT COUNT(t) FROM WorkflowTaskEntity t WHERE t.assigneUser.id = :assigneAId AND t.statut = :statut")
    Page<WorkflowTaskEntity> findByAssigneAIdAndStatut(
            @org.springframework.data.repository.query.Param("assigneAId") UUID assigneAId,
            @org.springframework.data.repository.query.Param("statut") StatutWorkflowTache statut,
            Pageable pageable);

    /**
     * Dénombre le total de tâches ayant un certain statut pour un utilisateur donné
     * (utilisé pour les badges de notification dans la barre de navigation de l'ERP).
     *
     * @param assigneAId Identifiant de l'agent concerné.
     * @param statut     Statut ciblé (ex: EN_ATTENTE).
     * @return Nombre total de tâches correspondant au filtre.
     */
    @org.springframework.data.jpa.repository.Query("SELECT COUNT(t) FROM WorkflowTaskEntity t WHERE t.assigneUser.id = :assigneAId AND t.statut = :statut")
    long countByAssigneAIdAndStatut(
            @org.springframework.data.repository.query.Param("assigneAId") UUID assigneAId,
            @org.springframework.data.repository.query.Param("statut") StatutWorkflowTache statut);

    /**
     * Recherche les tâches dont l'échéance SLA est dépassée et qui sont toujours en attente d'approbation.
     * Méthode exploitée par les batchs planifiés de surveillance SLA pour envoyer des alertes ou escalader.
     *
     * @param maintenant Horodatage de référence pour vérifier le dépassement d'échéance.
     * @return Liste des tâches en souffrance / hors délai.
     */
    @Query("SELECT t FROM WorkflowTaskEntity t WHERE t.statut = com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache.PENDING AND t.dateEcheance IS NOT NULL AND t.dateEcheance < :maintenant")
    List<WorkflowTaskEntity> findTachesEnDepassementSla(@Param("maintenant") Instant maintenant);

    /**
     * Par code de définition : tâches en attente, celles dont l'échéance est
     * passée, et l'arrivée de la plus ancienne. Sert aux métriques des circuits.
     */
    @Query("""
            SELECT d.code, COUNT(t),
                   SUM(CASE WHEN t.dateEcheance IS NOT NULL AND t.dateEcheance < :maintenant THEN 1 ELSE 0 END),
                   MIN(t.dateCreation)
            FROM WorkflowTaskEntity t JOIN t.workflowInstance i JOIN i.workflowDefinition d
            WHERE t.statut = com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache.PENDING
            GROUP BY d.code""")
    List<Object[]> statistiquesEnAttente(@Param("maintenant") Instant maintenant);

    /**
     * Périmètre de la boîte de réception d'une personne : les tâches des postes
     * qu'elle occupe (hors dossiers qu'elle a elle-même initiés), et celles qui
     * lui reviennent en propre (sans poste, révision de son dossier, déjà
     * décidées). Partagé par la liste paginée et par sa synthèse, pour que les
     * compteurs portent exactement sur les mêmes tâches que la liste. Une tâche
     * en attente d'une instance suspendue n'y figure pas : elle ne se décide
     * pas avant la reprise.
     */
    String BOITE_DE_RECEPTION = """
            FROM WorkflowTaskEntity t
                LEFT JOIN t.workflowInstance i
                LEFT JOIN i.initiateur ini
                LEFT JOIN i.initiateurEmploye inie
                LEFT JOIN i.uniteOrganisationnelle u
                LEFT JOIN i.workflowDefinition d
                LEFT JOIN t.etapeDefinition e
            WHERE t.statut = :statut AND (
                (t.assignePoste.id IN :postes AND (ini.id IS NULL OR ini.id <> :moi))
                OR (t.assigneUser.id = :moi AND (t.assignePoste IS NULL OR ini.id = :moi
                    OR t.statut <> com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache.PENDING)))
                AND (t.statut <> com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache.PENDING
                    OR i.statut <> com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance.SUSPENDU)
            """;

    /**
     * Filtres facultatifs de la liste. Aucun paramètre n'est jamais nul : un
     * paramètre nul se lie sans type sous PostgreSQL et fait échouer la
     * requête. « Tous les domaines » passe par un drapeau, la recherche vide
     * par le motif {@code %}.
     */
    String FILTRES_BOITE_DE_RECEPTION = """
            AND (:tousDomaines = true OR d.domaine = :domaine)
            AND (:enRetardSeul = false OR (t.dateEcheance IS NOT NULL AND t.dateEcheance < :maintenant))
            AND (LOWER(COALESCE(d.intitule, '')) LIKE :recherche
                OR LOWER(COALESCE(e.intitule, '')) LIKE :recherche
                OR LOWER(COALESCE(t.intituleAction, '')) LIKE :recherche
                OR LOWER(i.entityId) LIKE :recherche
                OR LOWER(i.entityName) LIKE :recherche
                OR LOWER(COALESCE(u.intitule, '')) LIKE :recherche
                OR LOWER(CONCAT(COALESCE(ini.prenom, ''), ' ', COALESCE(ini.nom, ''))) LIKE :recherche
                OR LOWER(CONCAT(COALESCE(inie.prenom, ''), ' ', COALESCE(inie.nom, ''))) LIKE :recherche)
            """;

    /**
     * Une page de la boîte de réception, filtrée.
     *
     * @param domaine      domaine retenu ; ignoré quand {@code tousDomaines}
     * @param recherche    motif {@code LIKE} déjà en minuscules ({@code %} = tout)
     * @param enRetardSeul ne garder que les tâches dont l'échéance est passée
     */
    @Query(value = "SELECT t " + BOITE_DE_RECEPTION + FILTRES_BOITE_DE_RECEPTION,
            countQuery = "SELECT COUNT(t) " + BOITE_DE_RECEPTION + FILTRES_BOITE_DE_RECEPTION)
    Page<WorkflowTaskEntity> findBoiteDeReception(
            @Param("moi") UUID moi,
            @Param("postes") java.util.Collection<UUID> postes,
            @Param("statut") StatutWorkflowTache statut,
            @Param("tousDomaines") boolean tousDomaines,
            @Param("domaine") WorkflowDomaine domaine,
            @Param("recherche") String recherche,
            @Param("enRetardSeul") boolean enRetardSeul,
            @Param("maintenant") Instant maintenant,
            Pageable pageable);

    /**
     * Synthèse de la boîte de réception, sans filtre : par domaine du circuit,
     * le nombre de tâches et celui des tâches en retard. Une ligne par domaine
     * présent ({@code [WorkflowDomaine|null, Long, Long]}).
     */
    @Query("SELECT d.domaine, COUNT(t), "
            + "SUM(CASE WHEN t.dateEcheance IS NOT NULL AND t.dateEcheance < :maintenant THEN 1 ELSE 0 END) "
            + BOITE_DE_RECEPTION + " GROUP BY d.domaine")
    List<Object[]> syntheseBoiteDeReception(
            @Param("moi") UUID moi,
            @Param("postes") java.util.Collection<UUID> postes,
            @Param("statut") StatutWorkflowTache statut,
            @Param("maintenant") Instant maintenant);

    /** Tâches d'un ensemble d'instances, dans un statut donné (valideurs attendus sur une page d'instances). */
    List<WorkflowTaskEntity> findByWorkflowInstanceIdInAndStatut(java.util.Collection<UUID> instances,
                                                                 StatutWorkflowTache statut);

    /** Instances en cours dont au moins une tâche en attente a dépassé son échéance. */
    @Query("""
            SELECT COUNT(DISTINCT i.id) FROM WorkflowTaskEntity t JOIN t.workflowInstance i
            WHERE t.statut = com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache.PENDING
                AND t.dateEcheance IS NOT NULL AND t.dateEcheance < :maintenant
                AND i.statut = com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance.EN_COURS
                AND (:avecEssais = true OR i.entityName <> 'ESSAI_CIRCUIT')
            """)
    long compterInstancesEnRetard(@Param("maintenant") Instant maintenant, @Param("avecEssais") boolean avecEssais);
}
