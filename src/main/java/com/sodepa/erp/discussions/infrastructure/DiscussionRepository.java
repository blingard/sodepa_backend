package com.sodepa.erp.discussions.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface DiscussionRepository extends JpaRepository<DiscussionEntity, UUID> {

    Optional<DiscussionEntity> findByClePrivee(String clePrivee);

    /** Crée la discussion privée, sans effet si elle existe : deux personnes peuvent l'ouvrir au même instant. */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO discussions (id, type, cle_privee, dernier_numero, cree_par, date_creation) "
            + "VALUES (:id, 'PRIVEE', :cle, 0, :auteur, :date) ON CONFLICT DO NOTHING")
    void creerPriveeSiAbsente(@Param("id") UUID id, @Param("cle") String clePrivee, @Param("auteur") UUID auteur,
                              @Param("date") Instant date);

    /** Crée le canal de cette unité, sans effet s'il existe. */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO discussions (id, type, dernier_numero, cree_par, date_creation) "
            + "VALUES (:unite, 'UNITE', 0, :auteur, :date) ON CONFLICT DO NOTHING")
    void creerCanalSiAbsent(@Param("unite") UUID unite, @Param("auteur") UUID auteur, @Param("date") Instant date);
}
