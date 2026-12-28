package com.sodepa.erp.budgetaire.projet.infrastructure.repo;

import com.sodepa.erp.budgetaire.projet.infrastructure.entities.OrigineProjetEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Accès à l'origine des lignes consolidées. */
public interface OrigineProjetRepository extends JpaRepository<OrigineProjetEntity, UUID> {

    List<OrigineProjetEntity> findByProjetLigneId(UUID projetLigneId);
}
