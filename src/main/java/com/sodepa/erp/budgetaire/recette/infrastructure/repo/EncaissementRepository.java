package com.sodepa.erp.budgetaire.recette.infrastructure.repo;

import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EncaissementEntity;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Accès aux encaissements. */
public interface EncaissementRepository extends JpaRepository<EncaissementEntity, UUID> {

    Optional<EncaissementEntity> findByCle(String cle);

    /** Deux envois simultanés de la même clé passent l'un après l'autre ; libéré en fin de transaction. */
    @Query(value = "SELECT CAST(pg_advisory_xact_lock(hashtextextended(:cle, 0)) AS varchar)", nativeQuery = true)
    String retenirCle(@Param("cle") String cle);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EncaissementEntity e where e.id = :id")
    Optional<EncaissementEntity> verrouiller(@Param("id") UUID id);

    /** Encaissements du périmètre ; ceux dont l'unité est inconnue ne se voient qu'avec la vue globale. */
    @Query("select e from EncaissementEntity e where e.etat in :etats and e.dateEncaissement between :debut and :fin"
            + " and (:structureId is null or e.structureId = :structureId)"
            + " and (lower(e.reference) like :texte or lower(coalesce(e.payeur, '')) like :texte"
            + " or lower(coalesce(e.natureIndiquee, '')) like :texte or lower(coalesce(e.uniteIndiquee, '')) like :texte)"
            + " and (:toutes = true or e.structureId in :structures)")
    Page<EncaissementEntity> rechercher(@Param("etats") Collection<EtatEncaissement> etats,
                                        @Param("debut") LocalDate debut, @Param("fin") LocalDate fin,
                                        @Param("structureId") UUID structureId, @Param("texte") String texte,
                                        @Param("toutes") boolean toutes, @Param("structures") Collection<UUID> structures,
                                        Pageable pageable);

    List<EncaissementEntity> findByEtatInAndDateEncaissementBetweenOrderByDateEncaissement(
            Collection<EtatEncaissement> etats, LocalDate debut, LocalDate fin);

    /**
     * Lignes de produits d'une structure et d'une nature sur un exercice : une
     * seule attendue, plusieurs si la nature est répartie entre des activités.
     */
    @Query("select l.id from LigneBudgetaireEntity l join NatureBudgetaireEntity n on n.id = l.natureId"
            + " where l.exerciceId = :exerciceId and l.structureId = :structureId and l.natureId = :natureId"
            + " and n.sens = com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire.RECETTE")
    List<UUID> lignesDeProduits(@Param("exerciceId") UUID exerciceId, @Param("structureId") UUID structureId,
                                @Param("natureId") UUID natureId);

    /** Réalisé des lignes, relu en base : {@code [ligne, réalisé]}. Le moteur l'écrit hors du contexte de persistance. */
    @Query("select s.ligneId, s.realise from SituationLigneEntity s where s.ligneId in :ligneIds")
    List<Object[]> realises(@Param("ligneIds") Collection<UUID> ligneIds);

    /** Structure active de l'unité désignée par son code ou son intitulé, sans accents ni casse. */
    @Query(value = "SELECT CAST(s.id AS varchar) FROM budget_structure s"
            + " JOIN unites_organisationnelles u ON u.id = s.unite_id"
            + " WHERE s.actif AND (sodepa_cle(u.code) = sodepa_cle(:unite) OR sodepa_cle(u.intitule) = sodepa_cle(:unite))",
            nativeQuery = true)
    List<String> structuresNommees(@Param("unite") String unite);

    /** Nature de recette active désignée par son code ou son libellé, sans accents ni casse. */
    @Query(value = "SELECT CAST(id AS varchar) FROM budget_nature WHERE actif AND sens = 'RECETTE'"
            + " AND (sodepa_cle(code) = sodepa_cle(:nature) OR sodepa_cle(libelle) = sodepa_cle(:nature))",
            nativeQuery = true)
    List<String> naturesNommees(@Param("nature") String nature);
}
