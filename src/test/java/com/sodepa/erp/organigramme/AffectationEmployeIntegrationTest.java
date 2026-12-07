package com.sodepa.erp.organigramme;

import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.*;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.*;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Changelog 51.0 sur un vrai PostgreSQL (US-HAB-001, RG-HAB-004) : une
 * affectation désigne un employé, jamais un compte, et le dossier de l'employé
 * ne garde plus de poste. Les lectures par le compte (droits, hiérarchie)
 * passent par le compte de l'employé affecté.
 */
class AffectationEmployeIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AffectationPosteRepository affectations;

    private PosteEntity posteDaf;
    private EmployeEntity paul;

    @BeforeEach
    void preparer() {
        UUID uniteId = UUID.randomUUID();
        em.persist(UniteOrganisationnelleEntity.builder().id(uniteId).code("IT_DAF").intitule("Direction financière")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION).materializedPath("/IT_DAF")
                .dateCreation(LocalDate.of(2000, 1, 1)).build());
        posteDaf = PosteEntity.builder().id(UUID.randomUUID()).codePoste("IT_POSTE_DAF").intitule("Directeur financier")
                .uniteOrganisationnelle(em.find(UniteOrganisationnelleEntity.class, uniteId))
                .categorieConvention(CategorieConvention.CADRE_DIRIGEANT).build();
        em.persist(posteDaf);
        UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID()).username("paul.mbarga").nom("Mbarga")
                .prenom("Paul").email("paul@it.sodepa.cm").iam(UUID.randomUUID()).actif(true)
                .natureCompte(NatureCompte.EMPLOYE).build();
        em.persist(compte);
        paul = EmployeEntity.builder().id(UUID.randomUUID()).matricule("IT-0001").nom("Mbarga").prenom("Paul")
                .sexe(Sexe.M).dateNaissance(LocalDate.of(1990, 1, 1)).situationMatrimoniale(SituationMatrimoniale.CELIBATAIRE)
                .nombreEnfantsACharge(0).typeContrat(TypeContrat.CDI).dateEmbauche(LocalDate.of(2026, 1, 1))
                .statutActivite(StatutActivite.EN_FONCTION).utilisateur(compte).build();
        em.persist(paul);
        em.flush();
    }

    @Test
    @DisplayName("le schéma vient de Liquibase : employe_id obligatoire, clé vers rh_employes, plus de compte ni de poste copié")
    void schemaLiquibase() {
        Map<String, Object> colonne = jdbc.queryForMap("""
                select is_nullable, data_type from information_schema.columns
                where table_name = 'affectations_postes' and column_name = 'employe_id'""");
        assertEquals("NO", colonne.get("is_nullable"));
        assertEquals("uuid", colonne.get("data_type"));

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from information_schema.referential_constraints rc
                join information_schema.key_column_usage k on k.constraint_name = rc.constraint_name
                where rc.constraint_name = 'fk_affectation_employe' and k.column_name = 'employe_id'""", Integer.class));

        assertEquals(0, jdbc.queryForObject("""
                select count(*) from information_schema.columns
                where (table_name = 'affectations_postes' and column_name = 'utilisateur_id')
                   or (table_name = 'rh_employes' and column_name = 'poste_id')""", Integer.class));
    }

    @Test
    @DisplayName("une affectation sans employé est refusée par la base")
    void affectationSansEmployeRefusee() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into affectations_postes (id, poste_id, type_affectation, date_debut, statut)
                values (?, ?, 'TITULAIRE', current_date, 'ACTIF')""", UUID.randomUUID(), posteDaf.getId()));
    }

    @Test
    @DisplayName("une affectation vers un identifiant qui n'est pas celui d'un employé est refusée par la base")
    void affectationVersUnNonEmployeRefusee() {
        // Le compte de l'employé n'est pas un employé : la clé vise rh_employes.
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into affectations_postes (id, employe_id, poste_id, type_affectation, date_debut, statut)
                values (?, ?, ?, 'TITULAIRE', current_date, 'ACTIF')""",
                UUID.randomUUID(), paul.getUtilisateur().getId(), posteDaf.getId()));
    }

    @Test
    @DisplayName("les lectures par le compte trouvent l'affectation de l'employé ; le poste actuel vient de l'affectation")
    void lecturesParLeCompteEtPosteActuel() {
        AffectationPosteEntity affectation = AffectationPosteEntity.builder().id(UUID.randomUUID()).employe(paul).poste(posteDaf)
                .typeAffectation(TypeAffectation.TITULAIRE).dateDebut(LocalDate.of(2026, 1, 1))
                .statut(StatutAffectation.ACTIF).build();
        em.persist(affectation);
        em.flush();
        em.clear();

        UUID compteId = paul.getUtilisateur().getId();
        List<AffectationPosteEntity> parCompte = affectations.findByEmployeUtilisateurIdAndStatut(compteId, StatutAffectation.ACTIF);
        assertEquals(1, parCompte.size());
        assertEquals(compteId, parCompte.get(0).compte().getId());
        assertEquals(1, affectations.findByEmployeUtilisateurId(compteId).size());

        PostesOccupes postes = new PostesOccupes(affectations);
        assertEquals(posteDaf.getId(), postes.posteActuel(paul.getId()).orElseThrow().getId());
        assertEquals(posteDaf.getId(), postes.postesActuels(List.of(paul.getId())).get(paul.getId()).getId());
        assertEquals(List.of(paul.getId()), postes.titulaires(posteDaf.getId()).stream().map(EmployeEntity::getId).toList());
    }
}
