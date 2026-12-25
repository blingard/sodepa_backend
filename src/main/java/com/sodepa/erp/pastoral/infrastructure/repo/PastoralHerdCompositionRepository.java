package com.sodepa.erp.pastoral.infrastructure.repo;

import com.sodepa.erp.pastoral.infrastructure.entities.PastoralHerdCompositionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `PastoralHerdCompositionRepository`.
 */
@Repository
public interface PastoralHerdCompositionRepository extends JpaRepository<PastoralHerdCompositionEntity, UUID> {
    List<PastoralHerdCompositionEntity> findByAnneeExerciceOrderByDateInventaireDesc(Integer annee);
    Optional<PastoralHerdCompositionEntity> findByRanchIdAndAnneeExercice(UUID ranchId, Integer annee);

    /** Inventaire déjà établi pour ce ranch et cet exercice : [id, exercice — date d'inventaire]. */
    @org.springframework.data.jpa.repository.Query(value = "SELECT CAST(id AS varchar), 'Inventaire ' || annee_exercice"
            + " || ' du ' || to_char(date_inventaire, 'DD/MM/YYYY') FROM pastoral_herd_compositions"
            + " WHERE CAST(ranch_id AS varchar) = :ranch AND CAST(annee_exercice AS varchar) = :annee", nativeQuery = true)
    List<Object[]> memeInventaire(@org.springframework.data.repository.query.Param("ranch") String ranch,
                                  @org.springframework.data.repository.query.Param("annee") String annee);
}
