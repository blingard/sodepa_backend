package com.sodepa.erp.paie.infrastructure.repo;

import com.sodepa.erp.paie.infrastructure.entities.VariablePaieEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `VariablePaieRepository`.
 */
@Repository
public interface VariablePaieRepository extends JpaRepository<VariablePaieEntity, UUID> {
    List<VariablePaieEntity> findByPeriodeId(UUID periodeId);
    List<VariablePaieEntity> findByPeriodeIdAndEmployeId(UUID periodeId, UUID employeId);

    /**
     * Variables de même rubrique (à la casse, aux accents et aux espaces près)
     * pour cet employé sur cette période : [id, rubrique — montant].
     */
    @org.springframework.data.jpa.repository.Query(value = "SELECT CAST(id AS varchar), code_rubrique || ' — '"
            + " || CAST(montant AS varchar) || ' FCFA' FROM paie_variables_mensuelles"
            + " WHERE CAST(periode_id AS varchar) = :periode AND CAST(employe_id AS varchar) = :employe"
            + " AND sodepa_cle(code_rubrique) = :rubrique", nativeQuery = true)
    List<Object[]> memeRubrique(@org.springframework.data.repository.query.Param("periode") String periode,
                                @org.springframework.data.repository.query.Param("employe") String employe,
                                @org.springframework.data.repository.query.Param("rubrique") String rubrique);
}
