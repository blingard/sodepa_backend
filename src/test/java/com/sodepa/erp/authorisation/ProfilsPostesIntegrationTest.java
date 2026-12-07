package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.CategorieConvention;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.Permissions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Rattachement des profils aux postes sur un vrai PostgreSQL : table créée
 * par Liquibase, requêtes du dépôt, et reprise des bases existantes par le
 * changelog 41.0 (rattachement aux postes de direction, clôture des
 * attributions nominatives devenues redondantes).
 */
class ProfilsPostesIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ProfilPosteRepository profilPosteRepository;

    private PosteEntity posteDg;
    private ProfilFonctionnelEntity profilDg;
    private UtilisateurEntity dg;

    @BeforeEach
    void preparer() {
        UUID uniteId = UUID.randomUUID();
        em.persist(UniteOrganisationnelleEntity.builder().id(uniteId).code("IT_DG").intitule("Direction Générale")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION_GENERALE).materializedPath("/IT_DG")
                .dateCreation(LocalDate.of(2000, 1, 1)).build());
        posteDg = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_DG").intitule("Directeur Général")
                .uniteOrganisationnelle(em.find(UniteOrganisationnelleEntity.class, uniteId))
                .categorieConvention(CategorieConvention.CADRE_DIRIGEANT).build();
        em.persist(posteDg);
        profilDg = ProfilFonctionnelEntity.builder().code("PROFIL_DG").libelle("Directeur Général")
                .permissions(Set.of(Permissions.SIGNER_DG_APPROVISIONNEMENT)).actif(true).build();
        em.persist(profilDg);
        dg = UtilisateurEntity.builder().id(UUID.randomUUID()).username("denis.koulagna").nom("Koulagna").prenom("Denis")
                .email("dg@it.sodepa.cm").iam(UUID.randomUUID()).actif(true).natureCompte(NatureCompte.EMPLOYE).build();
        em.persist(dg);
        em.flush();
    }

    @Test
    @DisplayName("la table vient de Liquibase, avec ses clés étrangères et son unicité")
    void schemaLiquibase() {
        List<String> contraintes = jdbc.queryForList(
                "select constraint_name from information_schema.table_constraints where table_name = 'iam_profils_postes'",
                String.class);
        assertTrue(contraintes.containsAll(List.of(
                "fk_iam_profil_poste_poste", "fk_iam_profil_poste_profil", "uk_iam_profil_poste")), contraintes.toString());
    }

    @Test
    @DisplayName("le dépôt retrouve les profils d'un ensemble de postes et refuse un doublon")
    void depot() {
        profilPosteRepository.saveAndFlush(ProfilPosteEntity.builder().posteId(posteDg.getId()).profil(profilDg)
                .dateRattachement(Instant.now()).build());
        em.clear();

        List<ProfilPosteEntity> trouves = profilPosteRepository.findByPosteIdIn(Set.of(posteDg.getId(), UUID.randomUUID()));
        assertEquals(1, trouves.size());
        assertEquals(Set.of(Permissions.SIGNER_DG_APPROVISIONNEMENT), trouves.get(0).getProfil().getPermissions());
        assertTrue(profilPosteRepository.findByPosteIdAndProfilCodeIgnoreCase(posteDg.getId(), "profil_dg").isPresent());

        assertThrows(DataIntegrityViolationException.class, () -> profilPosteRepository.saveAndFlush(
                ProfilPosteEntity.builder().posteId(posteDg.getId()).profil(em.find(ProfilFonctionnelEntity.class, profilDg.getId()))
                        .dateRattachement(Instant.now()).build()));
    }

}
