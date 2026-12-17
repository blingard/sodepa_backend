package com.sodepa.erp.organigramme.infrastructure.repo;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.sodepa.erp.organigramme.infrastructure.entities.DerogationPermissionEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDerogation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `DerogationPermissionRepository`.
 */
@Repository
public interface DerogationPermissionRepository extends JpaRepository<DerogationPermissionEntity, UUID> {
    List<DerogationPermissionEntity> findByUtilisateurIdAndStatut(UUID utilisateurId, StatutDerogation statut);
    List<DerogationPermissionEntity> findByUtilisateurId(UUID utilisateurId);

    /** Dérogations actives et non échues de la même permission au même compte : [id, permission jusqu'au …]. */
    @Query(value = "SELECT CAST(id AS varchar), permission || ' jusqu''au ' || to_char(date_fin, 'DD/MM/YYYY')"
            + " FROM derogations_permissions WHERE statut = 'ACTIVE' AND date_fin >= now()"
            + " AND CAST(utilisateur_id AS varchar) || '|' || sodepa_cle(permission) = :cle", nativeQuery = true)
    List<Object[]> enCoursMemePermission(@Param("cle") String cle);
}
