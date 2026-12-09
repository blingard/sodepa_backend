package com.sodepa.erp.ged;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Structure, parité JPA et garde-fous sécurité des changelogs Liquibase GED 52.0 / 53.0")
class GedLiquibaseChangelogStructureTest {

    private static final Path MASTER = Path.of("src/main/resources/db/changelog/db-changelog-master.yaml");
    private static final Path CHANGELOG_52 = Path.of("src/main/resources/db/changelog/db-changelog-52.0.yaml");
    private static final Path CHANGELOG_53 = Path.of("src/main/resources/db/changelog/db-changelog-53.0.yaml");
    private static final Path CHANGELOG_54 = Path.of("src/main/resources/db/changelog/db-changelog-54.0.yaml");
    private static final Path CHANGELOG_55 = Path.of("src/main/resources/db/changelog/db-changelog-55.0.yaml");

    private static final Set<String> EXPECTED_TABLES = Set.of(
            "ged_type_document",
            "ged_chrono_compteur",
            "ged_dossier",
            "ged_document",
            "ged_document_version",
            "ged_document_lien",
            "ged_acl",
            "ged_verrou",
            "ged_audit_evenement",
            "ged_audit_outbox",
            "ged_bordereau_elimination",
            "ged_bordereau_elimination_item",
            "gec_correspondant",
            "gec_courrier",
            "gec_imputation",
            "gec_bordereau",
            "gec_bordereau_courrier"
    );

    @Test
    @DisplayName("db-changelog-52.0.yaml est inclus dans master et crée les 15 tables GED/GEC avec garde-fous CHECK")
    @SuppressWarnings("unchecked")
    void changelog52DeclaresAllTablesAndSecurityGuards() throws IOException {
        Yaml yaml = new Yaml();

        Map<String, Object> masterMap;
        try (InputStream in = Files.newInputStream(MASTER)) {
            masterMap = yaml.load(in);
        }
        List<Map<String, Object>> includes = (List<Map<String, Object>>) masterMap.get("databaseChangeLog");
        List<String> includedFiles = includes.stream()
                .map(entry -> (Map<String, Object>) entry.get("include"))
                .filter(inc -> inc != null && inc.get("file") != null)
                .map(inc -> String.valueOf(inc.get("file")))
                .toList();
        assertThat(includedFiles).contains(
                "db/changelog/db-changelog-52.0.yaml",
                "db/changelog/db-changelog-53.0.yaml",
                "db/changelog/db-changelog-54.0.yaml",
                "db/changelog/db-changelog-55.0.yaml");

        String raw52 = Files.readString(CHANGELOG_52, StandardCharsets.UTF_8);
        String raw55 = Files.readString(CHANGELOG_55, StandardCharsets.UTF_8);
        String rawCombined = raw52 + "\n" + raw55;
        for (String table : EXPECTED_TABLES) {
            assertThat(rawCombined).contains("tableName: " + table);
        }
        assertThat(raw52).contains("chk_ged_doc_public_externe_guard");
        assertThat(raw52).contains("chk_ged_doc_confidentialite");
        assertThat(raw52).contains("chk_ged_doc_statut");
        assertThat(raw52).contains("chk_ged_acl_droit");
        assertThat(raw55).contains("chk_ged_elim_maker_checker_diff");
        assertThat(raw55).contains("chk_ged_elim_statut");
        assertThat(raw52).doesNotContain("DROP TABLE IF EXISTS ged_documents");
        assertThat(raw52).doesNotContain("ALTER TABLE ged_documents");
    }

    @Test
    @DisplayName("Chaque table et colonne des 15 entités JPA ged.core correspond exactement 1-à-1 aux changelogs 52.0 + 53.0")
    @SuppressWarnings("unchecked")
    void jpaEntitiesMatchChangelog52ColumnsOneToOne() throws Exception {
        Map<String, Set<String>> liquibaseTables = new TreeMap<>();
        for (Path changelog : List.of(CHANGELOG_52, CHANGELOG_53, CHANGELOG_54, CHANGELOG_55)) {
            try (InputStream in = Files.newInputStream(changelog)) {
                Map<String, Object> root = new Yaml().load(in);
                for (Map<String, Object> entry : (List<Map<String, Object>>) root.get("databaseChangeLog")) {
                    Map<String, Object> changeSet = (Map<String, Object>) entry.get("changeSet");
                    List<Map<String, Object>> preConditions = (List<Map<String, Object>>) changeSet.get("preConditions");
                    assertThat(preConditions).as("preConditions manquante pour %s", changeSet.get("id")).isNotEmpty();

                    for (Map<String, Object> change : (List<Map<String, Object>>) changeSet.get("changes")) {
                        Map<String, Object> createTable = (Map<String, Object>) change.get("createTable");
                        if (createTable != null) {
                            String tableName = String.valueOf(createTable.get("tableName")).toLowerCase(Locale.ROOT);
                            Set<String> cols = liquibaseTables.computeIfAbsent(tableName, k -> new TreeSet<>());
                            for (Map<String, Object> colWrapper : (List<Map<String, Object>>) createTable.get("columns")) {
                                Map<String, Object> col = (Map<String, Object>) colWrapper.get("column");
                                cols.add(String.valueOf(col.get("name")).toLowerCase(Locale.ROOT));
                            }
                        }
                        Map<String, Object> addColumn = (Map<String, Object>) change.get("addColumn");
                        if (addColumn != null) {
                            String tableName = String.valueOf(addColumn.get("tableName")).toLowerCase(Locale.ROOT);
                            Set<String> cols = liquibaseTables.computeIfAbsent(tableName, k -> new TreeSet<>());
                            for (Map<String, Object> colWrapper : (List<Map<String, Object>>) addColumn.get("columns")) {
                                Map<String, Object> col = (Map<String, Object>) colWrapper.get("column");
                                cols.add(String.valueOf(col.get("name")).toLowerCase(Locale.ROOT));
                            }
                        }
                    }
                }
            }
        }

        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        Map<String, Set<String>> jpaTables = new TreeMap<>();
        for (BeanDefinition def : scanner.findCandidateComponents("com.sodepa.erp.ged.core")) {
            Class<?> entityClass = Class.forName(def.getBeanClassName());
            Table tableAnn = entityClass.getAnnotation(Table.class);
            assertThat(tableAnn).as("@Table manquante sur %s", entityClass.getName()).isNotNull();
            String tableName = tableAnn.name().toLowerCase(Locale.ROOT);
            Set<String> cols = jpaTables.computeIfAbsent(tableName, k -> new TreeSet<>());
            for (Field field : entityClass.getDeclaredFields()) {
                Column colAnn = field.getAnnotation(Column.class);
                if (colAnn != null && !colAnn.name().isBlank()) {
                    cols.add(colAnn.name().toLowerCase(Locale.ROOT));
                }
                JoinColumn joinAnn = field.getAnnotation(JoinColumn.class);
                if (joinAnn != null && !joinAnn.name().isBlank()) {
                    cols.add(joinAnn.name().toLowerCase(Locale.ROOT));
                }
            }
        }

        assertThat(jpaTables.keySet()).isEqualTo(EXPECTED_TABLES);
        assertThat(liquibaseTables.keySet()).isEqualTo(EXPECTED_TABLES);

        Map<String, Set<String>> missingInLiquibase = new LinkedHashMap<>();
        Map<String, Set<String>> missingInJpa = new LinkedHashMap<>();
        for (String table : EXPECTED_TABLES) {
            Set<String> jpaCols = jpaTables.get(table);
            Set<String> liqCols = liquibaseTables.get(table);

            Set<String> diffLiq = new TreeSet<>(jpaCols);
            diffLiq.removeAll(liqCols);
            if (!diffLiq.isEmpty()) {
                missingInLiquibase.put(table, diffLiq);
            }

            Set<String> diffJpa = new TreeSet<>(liqCols);
            diffJpa.removeAll(jpaCols);
            if (!diffJpa.isEmpty()) {
                missingInJpa.put(table, diffJpa);
            }
        }

        assertThat(missingInLiquibase).as("Colonnes JPA absentes de db-changelog-52.0.yaml").isEmpty();
        assertThat(missingInJpa).as("Colonnes Liquibase absentes des entités JPA").isEmpty();
    }
}
