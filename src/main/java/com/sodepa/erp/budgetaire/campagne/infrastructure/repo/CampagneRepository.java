package com.sodepa.erp.budgetaire.campagne.infrastructure.repo;

import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.CampagneEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux campagnes. */
public interface CampagneRepository extends JpaRepository<CampagneEntity, UUID> {

    Optional<CampagneEntity> findByExerciceId(UUID exerciceId);

    /** Campagnes diffusées dont l'exercice se prépare encore ou vient d'ouvrir : celles qu'on relance. */
    @Query("select c from CampagneEntity c join ExerciceBudgetaireEntity x on x.id = c.exerciceId"
            + " where c.etat = com.sodepa.erp.budgetaire.campagne.application.EtatActe.SIGNE"
            + " and x.etat <> com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice.CLOS")
    List<CampagneEntity> aSuivre();
}
