package com.sodepa.erp.user.infrastructure.repo;

import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository pour l'entité UtilisateurEntity.
 */
public interface UserRepository extends JpaRepository<UtilisateurEntity, UUID> {

    Optional<UtilisateurEntity> findByUsername(String username);

    /** Plusieurs comptes d'un coup, pour nommer ceux que des fiches citent par leur identifiant de connexion. */
    List<UtilisateurEntity> findByUsernameIn(Collection<String> usernames);

    Optional<UtilisateurEntity> findByEmail(String email);

    List<UtilisateurEntity> findByActifTrueAndFinAccesBefore(LocalDate date);

    Page<UtilisateurEntity> findByNatureCompte(NatureCompte natureCompte, Pageable pageable);

    List<UtilisateurEntity> findByNatureCompteAndActifTrue(NatureCompte natureCompte);

    /**
     * Annuaire des comptes actifs, pour désigner une personne par saisie libre.
     *
     * <p>
     * Le motif est cherché dans « prénom nom » et dans « nom prénom » : la
     * personne qui tape « oumarou abbassi » ou « abbassi oumarou » vise le
     * même compte. Les accents sont retirés des deux côtés : par
     * {@code translate} ici, par l'appelant pour le motif. {@code translate}
     * est natif de PostgreSQL ; l'extension {@code unaccent} aurait demandé
     * un droit de superutilisateur à la migration.
     * </p>
     *
     * @param motif       motif {@code LIKE} déjà en minuscules et sans accents
     * @param accents     lettres accentuées à remplacer
     * @param sansAccents leur équivalent sans accent, position par position
     */
    @Query("SELECT u FROM UtilisateurEntity u WHERE u.actif = true AND ("
            + "CAST(function('translate', LOWER(CONCAT(u.prenom, ' ', u.nom)), :accents, :sansAccents) AS String) LIKE :motif OR "
            + "CAST(function('translate', LOWER(CONCAT(u.nom, ' ', u.prenom)), :accents, :sansAccents) AS String) LIKE :motif OR "
            + "LOWER(u.username) LIKE :motif)")
    Page<UtilisateurEntity> rechercherAnnuaire(
            @Param("motif") String motif,
            @Param("accents") String accents,
            @Param("sansAccents") String sansAccents,
            Pageable pageable
    );

    /**
     * Recherche multicritère des fiches complètes.
     *
     * <p>
     * Chaque critère est converti en chaîne : un critère absent serait sinon
     * lié sans type, et PostgreSQL, le prenant pour {@code bytea}, refuserait
     * {@code lower(bytea)} (500 dès qu'un critère manquait).
     * </p>
     */
    @Query("SELECT DISTINCT u FROM UtilisateurEntity u LEFT JOIN u.telephones t WHERE " +
           "(:nom IS NULL OR LOWER(u.nom) LIKE LOWER(CONCAT('%', CAST(:nom AS String), '%'))) AND " +
           "(:prenom IS NULL OR LOWER(u.prenom) LIKE LOWER(CONCAT('%', CAST(:prenom AS String), '%'))) AND " +
           "(:email IS NULL OR LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:email AS String), '%'))) AND " +
           "(:telephone IS NULL OR t LIKE CONCAT('%', CAST(:telephone AS String), '%')) AND " +
           "(:nature IS NULL OR u.natureCompte = :nature)")
    Page<UtilisateurEntity> searchUsers(
            @Param("nom") String nom,
            @Param("prenom") String prenom,
            @Param("email") String email,
            @Param("telephone") String telephone,
            @Param("nature") NatureCompte nature,
            Pageable pageable
    );

    /** Comptes de même e-mail, à la casse et aux espaces près : [id, identifiant — prénom nom]. */
    @Query(value = "SELECT CAST(id AS varchar), username || ' — ' || prenom || ' ' || nom FROM utilisateurs"
            + " WHERE sodepa_cle(email) = :cle", nativeQuery = true)
    List<Object[]> memeEmail(@Param("cle") String cle);

    /** Vrai si l'identifiant de connexion est déjà pris, quelle que soit sa casse. */
    boolean existsByUsernameIgnoreCase(String username);
}
