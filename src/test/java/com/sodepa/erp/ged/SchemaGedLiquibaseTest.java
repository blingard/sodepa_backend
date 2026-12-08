package com.sodepa.erp.ged;

import com.sodepa.erp.support.PostgresIntegrationTest;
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
 * Vérifie que toutes les tables et colonnes attendues par les entités JPA sous
 * {@code com.sodepa.erp.ged.core} proviennent exclusivement des changelogs Liquibase.
 */
@DisplayName("Schéma GED/GEC construit par Liquibase seul")
class SchemaGedLiquibaseTest extends PostgresIntegrationTest {

    private static final String BASE_LIQUIBASE_GED = "liquibase_ged_seul";
    private static final String PAQUET_GED_CORE = "com.sodepa.erp.ged.core";

    private static JdbcTemplate baseLiquibase;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeAll
    static void appliquerLesChangelogsAUneBaseVide() throws Exception {
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword());
             Statement s = c.createStatement()) {
            s.execute("DROP DATABASE IF EXISTS " + BASE_LIQUIBASE_GED);
            s.execute("CREATE DATABASE " + BASE_LIQUIBASE_GED);
        }
        String url = POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/" + BASE_LIQUIBASE_GED);
        DriverManagerDataSource source = new DriverManagerDataSource(url, POSTGRES.getUsername(), POSTGRES.getPassword());

        SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDataSource(source);
        liquibase.setChangeLog("classpath:db/changelog/db-changelog-master.yaml");
        liquibase.setResourceLoader(new DefaultResourceLoader());
        liquibase.afterPropertiesSet();

        baseLiquibase = new JdbcTemplate(source);
    }

    @Test
    @DisplayName("Chaque table et colonne des entités GED/GEC existe après les seuls changelogs")
    void lesEntitesGedNeDependentPasDeDdlAuto() {
        Map<String, Set<String>> attendu = colonnesAttenduesParLesEntites();
        Map<String, Set<String>> present = colonnesCreeesParLiquibase();

        assertThat(attendu.get("ged_document")).contains("id", "numero_chrono", "public_slug", "publie_externe_le");
        assertThat(attendu.get("ged_audit_outbox")).contains("id", "event_type", "payload", "synced");
        assertThat(attendu.get("gec_courrier")).contains("id", "document_id", "sens", "numero_registre");

        Map<String, Set<String>> manquant = new TreeMap<>();
        attendu.forEach((table, colonnes) -> {
            Set<String> absentes = new TreeSet<>(colonnes);
            absentes.removeAll(present.getOrDefault(table, Set.of()));
            if (!absentes.isEmpty()) {
                manquant.put(table, absentes);
            }
        });
        assertThat(manquant)
                .as("tables ou colonnes GED/GEC absentes des changelogs Liquibase")
                .isEmpty();
    }

    private Map<String, Set<String>> colonnesAttenduesParLesEntites() {
        MappingMetamodelImplementor metamodele = entityManagerFactory.unwrap(SessionFactoryImplementor.class)
                .getMappingMetamodel();
        Map<String, Set<String>> colonnes = new TreeMap<>();

        metamodele.forEachEntityDescriptor(entite -> {
            if (!entite.getMappedClass().getPackageName().startsWith(PAQUET_GED_CORE)) {
                return;
            }
            entite.getIdentifierMapping().forEachSelectable((i, s) -> ajouter(colonnes, s));
            entite.forEachSelectable((i, s) -> ajouter(colonnes, s));
        });
        metamodele.forEachCollectionDescriptor(collection -> {
            if (!collection.getOwnerEntityPersister().getMappedClass().getPackageName().startsWith(PAQUET_GED_CORE)) {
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
                rs -> {
                    colonnes.computeIfAbsent(rs.getString(1), t -> new TreeSet<>()).add(rs.getString(2));
                });
        return colonnes;
    }

    private static String normaliser(String nom) {
        String sansGuillemets = nom.replace("\"", "");
        int point = sansGuillemets.lastIndexOf('.');
        return (point >= 0 ? sansGuillemets.substring(point + 1) : sansGuillemets).toLowerCase(Locale.ROOT);
    }
}
