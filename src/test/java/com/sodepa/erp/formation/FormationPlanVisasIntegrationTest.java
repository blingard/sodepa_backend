package com.sodepa.erp.formation;

import com.sodepa.erp.formation.infrastructure.entities.FormationPlanEntity;
import com.sodepa.erp.formation.infrastructure.entities.StatutPlanFormation;
import com.sodepa.erp.formation.infrastructure.repo.FormationPlanRepository;
import com.sodepa.erp.support.PostgresIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Les auteurs des visas du plan de formation sont des colonnes créées par le
 * changelog 42.0, et non par {@code ddl-auto} : les remarques Liquibase en
 * témoignent.
 */
class FormationPlanVisasIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private FormationPlanRepository plans;

    @Autowired
    private EntityManager em;

    @Test
    @DisplayName("le changelog 42.0 crée les trois colonnes d'auteur, de type uuid")
    void colonnesDuChangelog() {
        assertEquals("EXECUTED", jdbc.queryForObject(
                "select exectype from databasechangelog where id = '42.0-01-auteurs-visas-plan-formation'", String.class));
        List<Map<String, Object>> colonnes = jdbc.queryForList("""
                select column_name, data_type,
                       col_description('rh_formation_plans'::regclass, ordinal_position) as remarque
                from information_schema.columns
                where table_name = 'rh_formation_plans'
                  and column_name in ('visa_sdrh_par', 'visa_daf_par', 'approbation_dg_par')
                order by column_name""");
        assertEquals(3, colonnes.size(), colonnes.toString());
        colonnes.forEach(c -> {
            assertEquals("uuid", c.get("data_type"), c.toString());
            assertNotNull(c.get("remarque"), "colonne créée hors Liquibase : " + c);
        });
    }

    @Test
    @DisplayName("les auteurs des visas sont enregistrés et relus")
    void auteursPersistes() {
        UUID sdrh = UUID.randomUUID();
        UUID daf = UUID.randomUUID();
        FormationPlanEntity plan = plans.saveAndFlush(FormationPlanEntity.builder().id(UUID.randomUUID()).anneeExercice(2031)
                .intitule("Plan 2031").statut(StatutPlanFormation.SOUMIS_DAF)
                .visaSdrh(true).visaSdrhPar(sdrh).visaDaf(true).visaDafPar(daf).build());
        em.clear();

        FormationPlanEntity relu = plans.findById(plan.getId()).orElseThrow();
        assertEquals(sdrh, relu.getVisaSdrhPar());
        assertEquals(daf, relu.getVisaDafPar());
        assertNull(relu.getApprobationDgPar());
    }
}
