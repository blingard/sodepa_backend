package com.sodepa.erp.budgetaire.execution.infrastructure.repo;

import com.sodepa.erp.budgetaire.execution.infrastructure.entities.SituationLigneEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Compteurs des lignes. Les écritures et la lecture sous verrou passent par
 * des requêtes natives qui lisent toujours la base : une entité déjà chargée
 * dans la transaction de l'appelant ne masque pas une valeur plus récente.
 */
public interface SituationLigneRepository extends JpaRepository<SituationLigneEntity, UUID> {

    /** Crée la situation d'une ligne qui n'en a pas encore ; sans effet sinon, même en concurrence. */
    @Modifying
    @Query(value = "INSERT INTO budget_ligne_situation "
            + "(ligne_id, credit_ouvert, mis_de_cote, engage, liquide, paye, realise) "
            + "VALUES (:ligneId, 0, 0, 0, 0, 0, 0) ON CONFLICT (ligne_id) DO NOTHING", nativeQuery = true)
    void creerSiAbsente(@Param("ligneId") UUID ligneId);

    /**
     * Verrouille les situations des lignes, dans l'ordre de leur identifiant,
     * et rend leurs compteurs. Une seconde opération sur l'une de ces lignes
     * attend la fin de la transaction ; l'ordre fixe évite qu'elles s'attendent
     * mutuellement.
     */
    @Query(value = "SELECT ligne_id AS \"ligneId\", credit_ouvert AS \"creditOuvert\", mis_de_cote AS \"misDeCote\", "
            + "engage AS \"engage\", liquide AS \"liquide\", paye AS \"paye\", realise AS \"realise\" "
            + "FROM budget_ligne_situation WHERE ligne_id IN (:ids) ORDER BY ligne_id FOR UPDATE", nativeQuery = true)
    List<CompteursLigne> verrouiller(@Param("ids") Collection<UUID> ids);

    @Modifying
    @Query(value = "UPDATE budget_ligne_situation SET credit_ouvert = :creditOuvert, mis_de_cote = :misDeCote, "
            + "engage = :engage, liquide = :liquide, paye = :paye, realise = :realise WHERE ligne_id = :ligneId",
            nativeQuery = true)
    void enregistrer(@Param("ligneId") UUID ligneId, @Param("creditOuvert") long creditOuvert,
                     @Param("misDeCote") long misDeCote, @Param("engage") long engage,
                     @Param("liquide") long liquide, @Param("paye") long paye, @Param("realise") long realise);

    interface CompteursLigne {
        UUID getLigneId();

        Long getCreditOuvert();

        Long getMisDeCote();

        Long getEngage();

        Long getLiquide();

        Long getPaye();

        Long getRealise();
    }
}
