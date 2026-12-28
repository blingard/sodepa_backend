package com.sodepa.erp.budgetaire.projet.infrastructure.repo;

import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetLigneEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Accès aux lignes des projets de budget. */
public interface ProjetLigneRepository extends JpaRepository<ProjetLigneEntity, UUID> {

    List<ProjetLigneEntity> findByProjetId(UUID projetId);
}
