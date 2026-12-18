package com.sodepa.erp.workflow.infrastructure.repo;

import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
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
 * Interface Spring Data JPA pour la gestion et le requêtage des modèles de circuits de validation.
 */
@Repository
public interface WorkflowDefinitionRepository extends JpaRepository<WorkflowDefinitionEntity, UUID> {

    /**
     * Recherche une définition de circuit par son code fonctionnel unique (ex: "WF-BUDGET-ENGAGEMENT").
     *
     * @param code Le code fonctionnel standardisé du circuit.
     * @return Un {@link Optional} contenant le circuit s'il existe.
     */
    Optional<WorkflowDefinitionEntity> findByCode(String code);

    /**
     * Vérifie si un circuit existe déjà en base de données pour un code donné.
     *
     * @param code Le code du circuit à vérifier.
     * @return {@code true} si un circuit possède déjà ce code, {@code false} sinon.
     */
    boolean existsByCode(String code);

    Page<WorkflowDefinitionEntity> findAllByActif(boolean actif, Pageable pageable);

    /**
     * Recherche le circuit actif configuré pour un métier et une unité organisationnelle donnés.
     *
     * @param metierId                Identifiant de l'opération métier.
     * @param uniteOrganisationnelleId Identifiant de l'unité propriétaire.
     * @return Le circuit actif correspondant.
     */
    Optional<WorkflowDefinitionEntity> findByMetierIdAndUniteOrganisationnelleIdAndActifTrue(UUID metierId, UUID uniteOrganisationnelleId);

    /**
     * Recherche le circuit actif par code métier et unité organisationnelle.
     *
     * @param metierCode              Code de l'opération métier (ex: "RECRUITMENT").
     * @param uniteOrganisationnelleId Identifiant de l'unité.
     * @return Le circuit actif correspondant.
     */
    @Query("SELECT w FROM WorkflowDefinitionEntity w WHERE w.metier.code = :metierCode AND w.uniteOrganisationnelle.id = :uniteId AND w.actif = true")
    Optional<WorkflowDefinitionEntity> findByMetierCodeAndUniteId(@Param("metierCode") String metierCode, @Param("uniteId") UUID uniteOrganisationnelleId);

    /**
     * Récupère tous les circuits rattachés à une unité organisationnelle.
     *
     * @param uniteOrganisationnelleId Identifiant de l'unité.
     * @return Liste des définitions de workflow.
     */
    List<WorkflowDefinitionEntity> findByUniteOrganisationnelleId(UUID uniteOrganisationnelleId);

    /**
     * Récupère les circuits transverses globaux (sans unité restreinte).
     *
     * @return Liste des workflows transverses.
     */
    List<WorkflowDefinitionEntity> findByUniteOrganisationnelleIsNullAndActifTrue();

    /**
     * Récupère tous les circuits de validation actifs associés à un domaine fonctionnel particulier.
     *
     * @param domaine Le domaine métier (BUDGET, RH, ACHATS, etc.).
     * @return Liste des circuits actifs dans ce domaine.
     */
    List<WorkflowDefinitionEntity> findByDomaineAndActifTrue(WorkflowDomaine domaine);

    /**
     * Récupère la totalité des circuits de validation actuellement actifs dans le système.
     *
     * @return Liste des définitions de workflow en état actif.
     */
    List<WorkflowDefinitionEntity> findAllByActifTrue();

    List<WorkflowDefinitionEntity> findByMetierId(UUID metierId);

    Optional<WorkflowDefinitionEntity> findFirstByMetierCodeAndActifTrue(String metierCode);

    /**
     * Circuits, page par page, pour l'écran d'administration. Les anciennes
     * versions (code marqué {@code #}) n'y figurent qu'à la demande. Aucun
     * paramètre n'est nul : un « tous » passe par un drapeau, la recherche vide
     * par le motif {@code %} (voir {@code WorkflowService.motifRecherche}).
     */
    @Query("""
            SELECT d FROM WorkflowDefinitionEntity d
                LEFT JOIN d.metier m
                LEFT JOIN d.uniteOrganisationnelle u
            WHERE (:avecArchives = true OR d.code NOT LIKE '%#%')
                AND (:tousStatuts = true OR d.actif = :actif)
                AND (:tousDomaines = true OR d.domaine = :domaine)
                AND (:toutesEntites = true OR d.entite = :entite)
                AND (LOWER(d.intitule) LIKE :recherche
                    OR LOWER(d.code) LIKE :recherche
                    OR LOWER(COALESCE(d.description, '')) LIKE :recherche
                    OR LOWER(COALESCE(m.title, '')) LIKE :recherche
                    OR LOWER(COALESCE(m.code, '')) LIKE :recherche
                    OR LOWER(COALESCE(u.intitule, '')) LIKE :recherche)
            """)
    Page<WorkflowDefinitionEntity> rechercher(
            @Param("avecArchives") boolean avecArchives,
            @Param("tousStatuts") boolean tousStatuts,
            @Param("actif") boolean actif,
            @Param("tousDomaines") boolean tousDomaines,
            @Param("domaine") WorkflowDomaine domaine,
            @Param("toutesEntites") boolean toutesEntites,
            @Param("entite") String entite,
            @Param("recherche") String recherche,
            Pageable pageable);

    /** Circuits courants (hors anciennes versions) comptés par état : {@code [actif, nombre]}. */
    /** Circuits courants (hors anciennes versions) en service portant sur cette entité. */
    @Query("SELECT d FROM WorkflowDefinitionEntity d WHERE d.entite = :entite AND d.actif = true AND d.code NOT LIKE '%#%'")
    List<WorkflowDefinitionEntity> actifsSurEntite(@Param("entite") String entite);

    /**
     * Circuits courants de même cible et de même intitulé, clé normalisée
     * (voir {@code ReglesCreationCircuit}) : [identifiant, code — intitulé].
     */
    @Query(value = "SELECT CAST(id AS varchar), code || ' — ' || intitule FROM workflows_definitions"
            + " WHERE code NOT LIKE '%#%' AND sodepa_cle(entite) || '|' || sodepa_cle(operation) || '|'"
            + " || sodepa_cle(intitule) = :cle", nativeQuery = true)
    List<Object[]> memeCircuit(@Param("cle") String cle);

    /** Circuits courants en service qui valident cette opération sous circuit. */
    @Query("SELECT d FROM WorkflowDefinitionEntity d WHERE d.operation = :operation AND d.actif = true AND d.code NOT LIKE '%#%'")
    List<WorkflowDefinitionEntity> actifsSurOperation(@Param("operation") String operation);

    @Query("SELECT d.actif, COUNT(d) FROM WorkflowDefinitionEntity d WHERE d.code NOT LIKE '%#%' GROUP BY d.actif")
    List<Object[]> compterParEtat();
}
