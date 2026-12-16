package com.sodepa.erp.messagerie.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BoiteMessagerieRepository extends JpaRepository<BoiteMessagerieEntity, UUID> {

    boolean existsByAdresse(String adresse);

    Optional<BoiteMessagerieEntity> findByAdresse(String adresse);

    Optional<BoiteMessagerieEntity> findByUtilisateurId(UUID utilisateurId);

    /** Boîtes à créer ou à retenter, les plus anciennes d'abord. */
    List<BoiteMessagerieEntity> findTop50ByStatutInOrderByDateModificationAsc(Collection<BoiteMessagerieEntity.Statut> statuts);

    List<BoiteMessagerieEntity> findAllByOrderByAdresseAsc();

    /** Boîtes partagées rattachées à l'un de ces postes. */
    @Query("SELECT DISTINCT b FROM BoiteMessagerieEntity b JOIN b.postes p "
            + "WHERE b.type = com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity.Type.PARTAGEE "
            + "AND p IN :postes ORDER BY b.nomAffiche")
    List<BoiteMessagerieEntity> findPartageesDesPostes(@Param("postes") Collection<UUID> postes);
}
