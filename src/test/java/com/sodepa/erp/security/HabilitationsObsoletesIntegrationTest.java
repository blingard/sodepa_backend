package com.sodepa.erp.security;

import com.sodepa.erp.organigramme.infrastructure.entities.CategorieConvention;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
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
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Changelog 43.0 sur un vrai PostgreSQL : les permissions obsolètes, qui ne
 * sont plus dans l'énumération, sont écrites en SQL comme les trouverait le
 * changelog sur une base existante ; il les efface des quatre tables
 * d'attribution, puis efface les profils de l'ancien budget, sans toucher au
 * reste. Rejouable. Même vérification pour 44.0 (comptabilité générale) et
 * 45.0 (notifications).
 */
class HabilitationsObsoletesIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    /**
     * Les changelogs 43.0 à 46.0 effaçaient aussi des permissions directes,
     * dans {@code utilisateur_permissions}, que le 50.0 supprime (US-HAB-001).
     * La table est recréée le temps du test pour les rejouer tels qu'ils ont
     * été appliqués ; le DDL de PostgreSQL est transactionnel, et la création
     * s'annule avec le reste du test.
     */
    @BeforeEach
    void recreerPermissionsDirectes() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS utilisateur_permissions (user_id UUID NOT NULL, permission VARCHAR(255))");
    }

    @Test
    @DisplayName("43.0 : obsolètes effacées partout, profils de l'ancien budget effacés, le reste intact")
    void effacement() throws Exception {
        UUID uniteId = UUID.randomUUID();
        em.persist(UniteOrganisationnelleEntity.builder().id(uniteId).code("IT_RANCH").intitule("Ranch de Ndokayo")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION_GENERALE).materializedPath("/IT_RANCH")
                .dateCreation(LocalDate.of(2000, 1, 1)).build());
        PosteEntity budget = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_CHEF_BUDGET")
                .intitule("Chef du Service du Budget").uniteOrganisationnelle(em.find(UniteOrganisationnelleEntity.class, uniteId))
                .categorieConvention(CategorieConvention.CADRE_DIRIGEANT)
                .permissions(new HashSet<>(Set.of(Permissions.ENGAGE_BUDGET))).build();
        em.persist(budget);
        UtilisateurEntity daf = UtilisateurEntity.builder().id(UUID.randomUUID()).username("desire.wetjeng")
                .nom("Wetjeng").prenom("Désiré").email("desire.wetjeng@it.sodepa.cm").iam(UUID.randomUUID()).actif(true)
                .natureCompte(NatureCompte.EMPLOYE).build();
        em.persist(daf);
        em.flush();

        ecrire("poste_permissions", "poste_id", budget.getId(), "VIEW_BUDGET", "BUDGET_VISA_SB", "CREATE_BANK");
        ecrire("utilisateur_permissions", "user_id", daf.getId(), "BUDGET_CLOTURE_EXERCICE", "VALIDATE_BUDGET_PLAN", "WORKFLOW_READ");
        jdbc.update("insert into derogations_permissions (id, utilisateur_id, permission, date_debut, date_fin, statut, date_creation) "
                + "values (?, ?, 'CHANGE_PASSWORD', now(), now() + interval '30 days', 'ACTIVE', now())", UUID.randomUUID(), daf.getId());
        UUID duo = profil("PROFIL_DUO", "VIEW_BUDGET");
        UUID drh = profil("PROFIL_DRH", "VISER_PLAN_FORMATION_SDRH", "UPDATE_POSTE");
        jdbc.update("insert into iam_affectations_profils (id, utilisateur_id, profil_id, date_debut, actif) values (?, ?, ?, current_date, true)",
                UUID.randomUUID(), daf.getId(), duo);
        jdbc.update("insert into iam_profils_postes (id, poste_id, profil_id, date_rattachement) values (?, ?, ?, now())",
                UUID.randomUUID(), budget.getId(), duo);

        for (int passage = 0; passage < 2; passage++) {
            for (String changeSet : new String[]{"43.0-01-effacer-permissions-obsoletes", "43.0-02-effacer-profils-ancien-budget"}) {
                HabilitationsObsoletesTest.requetes(changeSet).forEach(jdbc::execute);
            }
        }

        assertEquals(Set.of("ENGAGE_BUDGET"), lire("poste_permissions", "poste_id", budget.getId()));
        assertEquals(Set.of("BUDGET_CLOTURE_EXERCICE"), lire("utilisateur_permissions", "user_id", daf.getId()));
        assertEquals(0, compter("derogations_permissions"));
        assertEquals(Set.of("VISER_PLAN_FORMATION_SDRH"), lire("iam_profil_permissions", "profil_id", drh));
        assertEquals(1, compter("iam_profils_fonctionnels"));
        assertEquals(0, compter("iam_affectations_profils"));
        assertEquals(0, compter("iam_profils_postes"));
    }

    @Test
    @DisplayName("44.0 : les permissions que la comptabilité générale n'exige plus sont effacées, les autres restent")
    void effacementComptabiliteGenerale() throws Exception {
        UUID uniteId = UUID.randomUUID();
        em.persist(UniteOrganisationnelleEntity.builder().id(uniteId).code("IT_DAF").intitule("Direction administrative et financière")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION_GENERALE).materializedPath("/IT_DAF")
                .dateCreation(LocalDate.of(2000, 1, 1)).build());
        PosteEntity compta = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_CHEF_COMPTA")
                .intitule("Chef Service Comptable").uniteOrganisationnelle(em.find(UniteOrganisationnelleEntity.class, uniteId))
                .categorieConvention(CategorieConvention.CADRE_SUPERIEUR)
                .permissions(new HashSet<>(Set.of(Permissions.VIEW_ECRITURE))).build();
        em.persist(compta);
        UtilisateurEntity tresorier = UtilisateurEntity.builder().id(UUID.randomUUID()).username("tresorier.it")
                .nom("Tresorier").prenom("Test").email("tresorier@it.sodepa.cm").iam(UUID.randomUUID()).actif(true)
                .natureCompte(NatureCompte.EMPLOYE).build();
        em.persist(tresorier);
        em.flush();

        ecrire("poste_permissions", "poste_id", compta.getId(), "INIT_UPDATE_ECRITURE", "GET_FULL_ECRITURE_INFO");
        ecrire("utilisateur_permissions", "user_id", tresorier.getId(), "INIT_UPDATE_RELEVE_BANCAIRE", "VALIDATE_OR_REJECT_RELEVE_BANCAIRE");
        jdbc.update("insert into derogations_permissions (id, utilisateur_id, permission, date_debut, date_fin, statut, date_creation) "
                + "values (?, ?, 'GET_FULL_ECRITURE_INFO', now(), now() + interval '30 days', 'ACTIVE', now())", UUID.randomUUID(), tresorier.getId());
        UUID daf = profil("PROFIL_DAF_VALIDATION", "VIEW_ECRITURE", "VALIDATE_OR_REJECT_RELEVE_BANCAIRE");

        for (int passage = 0; passage < 2; passage++) {
            HabilitationsObsoletesTest.requetes("44.0-01-effacer-permissions-comptabilite").forEach(jdbc::execute);
        }

        assertEquals(Set.of("VIEW_ECRITURE"), lire("poste_permissions", "poste_id", compta.getId()));
        assertEquals(Set.of("INIT_UPDATE_RELEVE_BANCAIRE"), lire("utilisateur_permissions", "user_id", tresorier.getId()));
        assertEquals(0, compter("derogations_permissions"));
        assertEquals(Set.of("VIEW_ECRITURE"), lire("iam_profil_permissions", "profil_id", daf));
    }

    @Test
    @DisplayName("45.0 : la permission que les notifications n'exigent plus est effacée, les autres restent")
    void effacementNotifications() throws Exception {
        UUID uniteId = UUID.randomUUID();
        em.persist(UniteOrganisationnelleEntity.builder().id(uniteId).code("IT_CI").intitule("Cellule Informatique")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION_GENERALE).materializedPath("/IT_CI")
                .dateCreation(LocalDate.of(2000, 1, 1)).build());
        PosteEntity daf = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_DIRECTEUR_DAF")
                .intitule("Directeur DAF").uniteOrganisationnelle(em.find(UniteOrganisationnelleEntity.class, uniteId))
                .categorieConvention(CategorieConvention.CADRE_DIRIGEANT)
                .permissions(new HashSet<>(Set.of(Permissions.NOTIFY_PROVIDER))).build();
        em.persist(daf);
        UtilisateurEntity admin = UtilisateurEntity.builder().id(UUID.randomUUID()).username("admin.notif.it")
                .nom("Admin").prenom("Test").email("admin.notif@it.sodepa.cm").iam(UUID.randomUUID()).actif(true)
                .natureCompte(NatureCompte.HORS_EMPLOYE).build();
        em.persist(admin);
        em.flush();

        ecrire("poste_permissions", "poste_id", daf.getId(), "VALIDATE_NOTIFICATION");
        ecrire("utilisateur_permissions", "user_id", admin.getId(), "SUPERVISE_NOTIFICATIONS", "VALIDATE_NOTIFICATION");
        jdbc.update("insert into derogations_permissions (id, utilisateur_id, permission, date_debut, date_fin, statut, date_creation) "
                + "values (?, ?, 'VALIDATE_NOTIFICATION', now(), now() + interval '30 days', 'ACTIVE', now())", UUID.randomUUID(), admin.getId());
        UUID ci = profil("PROFIL_ADMIN_TECHNIQUE_CI", "CONFIGURE_NOTIFICATIONS", "VALIDATE_NOTIFICATION");

        for (int passage = 0; passage < 2; passage++) {
            HabilitationsObsoletesTest.requetes("45.0-01-effacer-permission-notifications").forEach(jdbc::execute);
        }

        assertEquals(Set.of("NOTIFY_PROVIDER"), lire("poste_permissions", "poste_id", daf.getId()));
        assertEquals(Set.of("SUPERVISE_NOTIFICATIONS"), lire("utilisateur_permissions", "user_id", admin.getId()));
        assertEquals(0, compter("derogations_permissions"));
        assertEquals(Set.of("CONFIGURE_NOTIFICATIONS"), lire("iam_profil_permissions", "profil_id", ci));
    }

    private UUID profil(String code, String... permissions) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into iam_profils_fonctionnels (id, code, libelle, mfa_requis, actif) values (?, ?, ?, false, true)",
                id, code, code);
        ecrire("iam_profil_permissions", "profil_id", id, permissions);
        return id;
    }

    private void ecrire(String table, String cle, UUID id, String... permissions) {
        for (String permission : permissions) {
            jdbc.update("insert into " + table + " (" + cle + ", permission) values (?, ?)", id, permission);
        }
    }

    private Set<String> lire(String table, String cle, UUID id) {
        return new HashSet<>(jdbc.queryForList("select permission from " + table + " where " + cle + " = ?", String.class, id));
    }

    private int compter(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }
}
