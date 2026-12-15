package com.sodepa.erp.messagerie.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DepartMessagerieRepository extends JpaRepository<DepartMessagerieEntity, UUID> {

    List<DepartMessagerieEntity> findByStatutInOrderByDateDepartAsc(Collection<DepartMessagerieEntity.Statut> statuts);

    List<DepartMessagerieEntity> findAllByOrderByDateDepartDesc();

    /**
     * Boîtes personnelles ouvertes dont le compte est désactivé et qui n'ont
     * pas encore de départ en cours : les départs à ouvrir.
     */
    @Query("SELECT b.id FROM BoiteMessagerieEntity b, UtilisateurEntity u "
            + "WHERE u.id = b.utilisateurId AND u.actif = false "
            + "AND b.type = com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity.Type.PERSONNELLE "
            + "AND b.statut = com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity.Statut.ACTIVE "
            + "AND NOT EXISTS (SELECT d.id FROM DepartMessagerieEntity d WHERE d.boiteId = b.id "
            + "AND d.statut = com.sodepa.erp.messagerie.infrastructure.DepartMessagerieEntity.Statut.EN_COURS)")
    List<UUID> boitesDeComptesDesactives();
}
