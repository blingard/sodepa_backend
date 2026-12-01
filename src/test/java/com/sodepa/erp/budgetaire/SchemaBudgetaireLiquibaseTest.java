package com.sodepa.erp.budgetaire;

import jakarta.persistence.EntityManagerFactory;
import liquibase.integration.spring.SpringLiquibase;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.metamodel.mapping.SelectableMapping;
import org.hibernate.metamodel.spi.MappingMetamodelImplementor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le schéma du module budgétaire vient entièrement de Liquibase.
 *
 * <p>
 * Au démarrage, Hibernate tourne en {@code ddl-auto=update} : une colonne
 * oubliée dans un changelog est créée en silence sur le poste du développeur,
 * puis manque sur une base gérée autrement. Ce test applique les seuls
 * changelogs à une base vide, puis compare avec les tables et colonnes que
 * les entités de {@code com.sodepa.erp.budgetaire} attendent, collections
 * comprises.
 * </p>
 */
@DisplayName("Schéma budgétaire construit par Liquibase seul")
class SchemaBudgetaireLiquibaseTest extends BudgetaireIntegrationTest {

    private static final String BASE_LIQUIBASE_SEULE = "liquibase_seul";
    private static final String PAQUET_BUDGETAIRE = "com.sodepa.erp.budgetaire";

    private static JdbcTemplate baseLiquibase;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeAll
    static void appliquerLesChangelogsAUneBaseVide() throws Exception {
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword());
             Statement s = c.createStatement()) {
            s.execute("DROP DATABASE IF EXISTS " + BASE_LIQUIBASE_SEULE);
            s.execute("CREATE DATABASE " + BASE_LIQUIBASE_SEULE);
        }
        String url = POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/" + BASE_LIQUIBASE_SEULE);
        DriverManagerDataSource source = new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword());

        SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDataSource(source);
        liquibase.setChangeLog("classpath:db/changelog/db-changelog-master.yaml");
        liquibase.setResourceLoader(new DefaultResourceLoader());
        liquibase.afterPropertiesSet();

        baseLiquibase = new JdbcTemplate(source);
    }

    @Test
    @DisplayName("Chaque table et colonne des entités budgétaires existe après les seuls changelogs")
    void lesEntitesBudgetairesNeDependentPasDeDdlAuto() {
        Map<String, Set<String>> attendu = colonnesAttenduesParLesEntites();
        Map<String, Set<String>> present = colonnesCreeesParLiquibase();

        // Garde-fou du test lui-même : la lecture du métamodèle voit bien les
        // colonnes d'une entité et celles d'une collection.
        assertThat(attendu.get("budget_ligne")).contains("id", "exercice_id", "credit_initial", "version");
        assertThat(attendu.get("budget_element_indicateur")).contains("element_id");
        Map<String, Set<String>> manquant = new TreeMap<>();
        attendu.forEach((table, colonnes) -> {
            Set<String> absentes = new TreeSet<>(colonnes);
            absentes.removeAll(present.getOrDefault(table, Set.of()));
            if (!absentes.isEmpty()) {
                manquant.put(table, absentes);
            }
        });
        assertThat(manquant)
                .as("tables ou colonnes attendues par les entités mais absentes des changelogs Liquibase")
                .isEmpty();
    }

    private Map<String, Set<String>> colonnesAttenduesParLesEntites() {
        MappingMetamodelImplementor metamodele = entityManagerFactory.unwrap(SessionFactoryImplementor.class)
                .getMappingMetamodel();
        Map<String, Set<String>> colonnes = new TreeMap<>();

        metamodele.forEachEntityDescriptor(entite -> {
            if (!entite.getMappedClass().getPackageName().startsWith(PAQUET_BUDGETAIRE)) {
                return;
            }
            entite.getIdentifierMapping().forEachSelectable((i, s) -> ajouter(colonnes, s));
            entite.forEachSelectable((i, s) -> ajouter(colonnes, s));
        });
        metamodele.forEachCollectionDescriptor(collection -> {
            if (!collection.getOwnerEntityPersister().getMappedClass().getPackageName().startsWith(PAQUET_BUDGETAIRE)) {
                return;
            }
            collection.getAttributeMapping().getKeyDescriptor().getKeyPart().forEachSelectable((i, s) -> ajouter(colonnes, s));
            collection.getAttributeMapping().getElementDescriptor().forEachSelectable((i, s) -> ajouter(colonnes, s));
        });
        return colonnes;
    }

    private static void ajouter(Map<String, Set<String>> colonnes, SelectableMapping s) {
        if (s.isFormula()) {
            return;
        }
        colonnes.computeIfAbsent(normaliser(s.getContainingTableExpression()), t -> new TreeSet<>())
                .add(normaliser(s.getSelectionExpression()));
    }

    private static Map<String, Set<String>> colonnesCreeesParLiquibase() {
        Map<String, Set<String>> colonnes = new TreeMap<>();
        baseLiquibase.query(
                "SELECT table_name, column_name FROM information_schema.columns WHERE table_schema = 'public'",
                (rs) -> {
                    colonnes.computeIfAbsent(rs.getString(1), t -> new TreeSet<>()).add(rs.getString(2));
                });
        return colonnes;
    }

    /** Sans guillemets ni schéma, en minuscules, comme PostgreSQL range les noms. */
    private static String normaliser(String nom) {
        String sansGuillemets = nom.replace("\"", "");
        int point = sansGuillemets.lastIndexOf('.');
        return (point >= 0 ? sansGuillemets.substring(point + 1) : sansGuillemets).toLowerCase(Locale.ROOT);
    }
}
