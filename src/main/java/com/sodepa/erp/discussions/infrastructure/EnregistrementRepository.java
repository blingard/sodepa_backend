package com.sodepa.erp.discussions.infrastructure;

import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity.Etat;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface EnregistrementRepository extends JpaRepository<EnregistrementEntity, UUID> {

    List<EnregistrementEntity> findByReunionIdOrderByLanceLeAsc(UUID reunionId);

    boolean existsByAppelIdAndEtat(UUID appelId, Etat etat);

    /** Ceux de cette salle dont le serveur vidéo n'a pas tout rendu, retenus le temps de la transaction. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EnregistrementEntity e WHERE e.appelId = :appel AND (e.etat = 'EN_COURS' OR EXISTS "
            + "(SELECT s FROM SonEntity s WHERE s.enregistrementId = e.id AND s.etat = 'EN_COURS'))")
    List<EnregistrementEntity> retenirInacheves(@Param("appel") UUID appel);

    @Query("SELECT DISTINCT e.appelId FROM EnregistrementEntity e WHERE e.etat = 'EN_COURS' OR EXISTS "
            + "(SELECT s FROM SonEntity s WHERE s.enregistrementId = e.id AND s.etat = 'EN_COURS')")
    List<UUID> sallesInachevees();

    @Query("SELECT e.id FROM EnregistrementEntity e WHERE e.etat = 'A_RANGER' "
            + "AND (e.videoPrisLe IS NULL OR e.videoPrisLe < :perime) ORDER BY e.lanceLe")
    List<UUID> videosARanger(@Param("perime") Instant perime);

    /** Un seul serveur y parvient. */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE EnregistrementEntity e SET e.videoPrisLe = :maintenant, e.videoEssais = e.videoEssais + 1 "
            + "WHERE e.id = :id AND e.etat = 'A_RANGER' AND (e.videoPrisLe IS NULL OR e.videoPrisLe < :perime)")
    int prendreVideo(@Param("id") UUID id, @Param("maintenant") Instant maintenant, @Param("perime") Instant perime);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE EnregistrementEntity e SET e.videoPrisLe = :maintenant WHERE e.id = :id AND e.etat = 'A_RANGER'")
    void garderVideo(@Param("id") UUID id, @Param("maintenant") Instant maintenant);

    @Query("SELECT e.id FROM EnregistrementEntity e WHERE e.texte = 'ATTENTE' AND e.etat IN ('A_RANGER', 'PRET') "
            + "AND (e.textePrisLe IS NULL OR e.textePrisLe < :perime) AND NOT EXISTS "
            + "(SELECT s FROM SonEntity s WHERE s.enregistrementId = e.id AND s.etat = 'EN_COURS') ORDER BY e.lanceLe")
    List<UUID> textesAFaire(@Param("perime") Instant perime);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE EnregistrementEntity e SET e.textePrisLe = :maintenant, e.texteEssais = e.texteEssais + 1 "
            + "WHERE e.id = :id AND e.texte = 'ATTENTE' AND (e.textePrisLe IS NULL OR e.textePrisLe < :perime)")
    int prendreTexte(@Param("id") UUID id, @Param("maintenant") Instant maintenant, @Param("perime") Instant perime);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE EnregistrementEntity e SET e.textePrisLe = :maintenant WHERE e.id = :id AND e.texte = 'ATTENTE'")
    void garderTexte(@Param("id") UUID id, @Param("maintenant") Instant maintenant);
}
