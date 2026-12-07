package com.sodepa.erp.authorisation.infrastructure.repo;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Rattachements des profils fonctionnels aux postes budgétés.
 */
@Repository
public interface ProfilPosteRepository extends JpaRepository<ProfilPosteEntity, UUID> {

    List<ProfilPosteEntity> findByPosteId(UUID posteId);

    /** Profils de plusieurs postes en une requête : un titulaire peut cumuler des affectations. */
    List<ProfilPosteEntity> findByPosteIdIn(Collection<UUID> posteIds);

    Optional<ProfilPosteEntity> findByPosteIdAndProfilCodeIgnoreCase(UUID posteId, String codeProfil);

    /** Postes auxquels ce profil est rattaché (contrôle SoD croisé et invalidation de cache). */
    List<ProfilPosteEntity> findByProfilId(UUID profilId);
}
