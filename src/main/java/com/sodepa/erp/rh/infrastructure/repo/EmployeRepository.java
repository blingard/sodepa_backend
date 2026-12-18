package com.sodepa.erp.rh.infrastructure.repo;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `EmployeRepository`.
 */
@Repository
public interface EmployeRepository extends JpaRepository<EmployeEntity, UUID>, JpaSpecificationExecutor<EmployeEntity> {
    Optional<EmployeEntity> findByMatricule(String matricule);
    Optional<EmployeEntity> findByUtilisateurId(UUID utilisateurId);
    boolean existsByUtilisateurId(UUID utilisateurId);
    List<EmployeEntity> findByUniteOrganisationnelleId(UUID uniteId);
    List<EmployeEntity> findByStatutActivite(StatutActivite statut);
    long countByStatutActivite(StatutActivite statut);

    /**
     * Employés de même identité (nom, prénom, date de naissance), à la casse,
     * aux accents et aux espaces près ; quand les deux fiches portent un numéro
     * CNPS, il doit aussi être le même : [id, matricule — prénom nom].
     *
     * @param identite {@code CleMetier.de(nom, prenom, dateNaissance)}
     * @param cnps     numéro CNPS normalisé, vide s'il n'est pas saisi
     */
    @Query(value = "SELECT CAST(id AS varchar), matricule || ' — ' || prenom || ' ' || nom FROM rh_employes"
            + " WHERE sodepa_cle(nom) || '|' || sodepa_cle(prenom) || '|' || coalesce(to_char(date_naissance, 'YYYY-MM-DD'), '')"
            + " = :identite AND (:cnps = '' OR sodepa_cle(numero_cnps) = '' OR sodepa_cle(numero_cnps) = :cnps)",
            nativeQuery = true)
    List<Object[]> memeIdentite(@Param("identite") String identite, @Param("cnps") String cnps);

    /**
     * Employés en fonction ou en essai à qui saisir une variable de paie :
     * {@code [id, matricule, nom, prénom]}, triés par nom, prénom puis
     * matricule, au plus {@code limite}. La recherche, normalisée comme
     * {@code CleMetier} et dont les jokers LIKE sont échappés, porte sur le
     * matricule, le nom, le prénom et « nom prénom » / « prénom nom » ; vide,
     * elle ne restreint rien.
     */
    @Query(value = "SELECT CAST(id AS varchar), matricule, nom, prenom FROM rh_employes"
            + " WHERE statut_activite IN ('EN_FONCTION', 'EN_ESSAI')"
            + " AND (:recherche = ''"
            + " OR sodepa_cle(matricule) LIKE '%' || :recherche || '%'"
            + " OR sodepa_cle(nom || ' ' || prenom) LIKE '%' || :recherche || '%'"
            + " OR sodepa_cle(prenom || ' ' || nom) LIKE '%' || :recherche || '%')"
            + " ORDER BY nom, prenom, matricule LIMIT :limite", nativeQuery = true)
    List<Object[]> saisissablesEnPaie(@Param("recherche") String recherche, @Param("limite") int limite);
}
