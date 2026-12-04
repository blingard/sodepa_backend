package com.sodepa.erp.authorisation.application;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.CategorieConvention;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.Permissions;
import jakarta.persistence.EntityManager;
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
 * Changelog 43.0 sur un vrai PostgreSQL : un poste, un compte et un profil qui
 * détiennent une ancienne permission reçoivent la permission propre, une
 * seule fois ; l'ancien budget ne transmet rien.
 */
class RepriseDesDetournementsIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("postes, comptes et profils reçoivent les permissions propres, rejouable, sans rien pour l'ancien budget")
    void repriseDesTroisTables() throws Exception {
        UUID uniteId = UUID.randomUUID();
        em.persist(UniteOrganisationnelleEntity.builder().id(uniteId).code("IT_RANCH").intitule("Ranch de Ndokayo")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION_GENERALE).materializedPath("/IT_RANCH")
                .dateCreation(LocalDate.of(2000, 1, 1)).build());
        PosteEntity chefRanch = poste(uniteId, "POSTE_CHEF_RANCH", Permissions.CREATE_BOVIN, Permissions.VIEW_BUDGET);
        PosteEntity budget = poste(uniteId, "POSTE_BUDGET", Permissions.VIEW_BUDGET, Permissions.CREATE_BUDGET_PLAN);
        UtilisateurEntity daf = UtilisateurEntity.builder().id(UUID.randomUUID()).username("desire.wetjeng").nom("Wetjeng")
                .prenom("Désiré").email("daf@it.sodepa.cm").iam(UUID.randomUUID()).actif(true)
                .permissions(new HashSet<>(Set.of(Permissions.SIGNER_DAF_APPROVISIONNEMENT))).build();
        em.persist(daf);
        ProfilFonctionnelEntity marches = ProfilFonctionnelEntity.builder().code("PROFIL_IT_MARCHES").libelle("Marchés")
                .permissions(new HashSet<>(Set.of(Permissions.CREATE_FOLDER, Permissions.VALIDATE_FOLDER))).actif(true).build();
        em.persist(marches);
        em.flush();

        for (int passage = 0; passage < 2; passage++) {
            jdbc.execute(RepriseDesDetournementsTest.sqlDuChangeSet("43.0-01-reprise-poste-permissions"));
            jdbc.execute(RepriseDesDetournementsTest.sqlDuChangeSet("43.0-02-reprise-utilisateur-permissions"));
            jdbc.execute(RepriseDesDetournementsTest.sqlDuChangeSet("43.0-03-reprise-iam-profil-permissions"));
        }

        assertEquals(Set.of("CREATE_BOVIN", "VIEW_BUDGET", "CREATE_SITE_EXPLOITATION", "CREATE_REFERENTIEL_TECHNIQUE"),
                permissions("poste_permissions", "poste_id", chefRanch.getId()));
        assertEquals(Set.of("VIEW_BUDGET", "CREATE_BUDGET_PLAN"),
                permissions("poste_permissions", "poste_id", budget.getId()));
        assertEquals(Set.of("SIGNER_DAF_APPROVISIONNEMENT", "VIEW_REGIE"),
                permissions("utilisateur_permissions", "user_id", daf.getId()));
        assertEquals(Set.of("CREATE_FOLDER", "VALIDATE_FOLDER", "ARCHIVE_DOCUMENT_GED", "SIGN_DOCUMENT_GED"),
                permissions("iam_profil_permissions", "profil_id", marches.getId()));
        // Rejoué deux fois, sans doublon.
        assertEquals(4, jdbc.queryForObject(
                "select count(*) from poste_permissions where poste_id = ?", Integer.class, chefRanch.getId()));
    }

    private PosteEntity poste(UUID uniteId, String code, Permissions... permissions) {
        PosteEntity poste = PosteEntity.builder().id(UUID.randomUUID()).codePoste(code).intitule(code)
                .uniteOrganisationnelle(em.find(UniteOrganisationnelleEntity.class, uniteId))
                .categorieConvention(CategorieConvention.CADRE_DIRIGEANT)
                .permissions(new HashSet<>(Set.of(permissions))).build();
        em.persist(poste);
        return poste;
    }

    private Set<String> permissions(String table, String cle, UUID id) {
        return new HashSet<>(jdbc.queryForList(
                "select permission from " + table + " where " + cle + " = ?", String.class, id));
    }
}
