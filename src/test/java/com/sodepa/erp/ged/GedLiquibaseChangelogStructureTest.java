package com.sodepa.erp.ged;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Structure et garde-fous sécurité du changelog Liquibase GED 52.0")
class GedLiquibaseChangelogStructureTest {

    private static final Path MASTER = Path.of("src/main/resources/db/changelog/db-changelog-master.yaml");
    private static final Path CHANGELOG_52 = Path.of("src/main/resources/db/changelog/db-changelog-52.0.yaml");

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
        assertThat(includedFiles).contains("db/changelog/db-changelog-52.0.yaml");

        String raw52 = Files.readString(CHANGELOG_52, StandardCharsets.UTF_8);
        for (String table : EXPECTED_TABLES) {
            assertThat(raw52).contains("tableName: " + table);
        }
        assertThat(raw52).contains("chk_ged_doc_public_externe_guard");
        assertThat(raw52).contains("chk_ged_doc_confidentialite");
        assertThat(raw52).contains("chk_ged_doc_statut");
        assertThat(raw52).contains("chk_ged_acl_droit");
        assertThat(raw52).doesNotContain("DROP TABLE IF EXISTS ged_documents");
        assertThat(raw52).doesNotContain("ALTER TABLE ged_documents");
    }
}
