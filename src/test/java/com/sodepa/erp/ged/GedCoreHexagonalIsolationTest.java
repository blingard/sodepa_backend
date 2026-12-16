package com.sodepa.erp.ged;

import com.sodepa.erp.ged.core.presentation.rest.GedCapabilitiesController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Garde-fou d'architecture et de sécurité :
 * <ul>
 *   <li>Garantit l'isolation hexagonale absolue de {@code com.sodepa.erp.ged.core} (extractible en Starter JAR).</li>
 *   <li>Interdit toute référence à un passe-droit administrateur implicite ({@code isAdmin} / compte en dur).</li>
 *   <li>Vérifie qu'aucun champ sensible n'est exposé dans la réponse des capacités GED.</li>
 * </ul>
 */
@DisplayName("Isolation hexagonale et absence de backdoor dans le module GED")
class GedCoreHexagonalIsolationTest {

    private static final Path GED_CORE_ROOT = Path.of("src/main/java/com/sodepa/erp/ged/core");
    private static final Path GED_MODULE_ROOT = Path.of("src/main/java/com/sodepa/erp/ged");
    private static final Pattern IMPORT_SODEPA = Pattern.compile(
            "^\\s*import\\s+(?:static\\s+)?(com\\.sodepa\\.erp\\.[a-zA-Z0-9_.*]+)\\s*;",
            Pattern.MULTILINE);
    private static final Pattern FORBIDDEN_BYPASS = Pattern.compile(
            "isAdmin|admin_maker|admin_checker",
            Pattern.CASE_INSENSITIVE);

    @Test
    @DisplayName("ged.core n'importe aucune classe du projet hôte en dehors de com.sodepa.erp.ged.core")
    void gedCoreHasZeroHostCoupling() throws IOException {
        assertTrue(Files.isDirectory(GED_CORE_ROOT), "Répertoire ged.core introuvable : " + GED_CORE_ROOT);
        List<String> violations = new ArrayList<>();

        try (Stream<Path> walk = Files.walk(GED_CORE_ROOT)) {
            for (Path file : walk.filter(p -> p.toString().endsWith(".java")).toList()) {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                Matcher matcher = IMPORT_SODEPA.matcher(content);
                while (matcher.find()) {
                    String imported = matcher.group(1);
                    if (!imported.startsWith("com.sodepa.erp.ged.core.")) {
                        violations.add(GED_CORE_ROOT.relativize(file) + " importe " + imported);
                    }
                }
            }
        }
        assertEquals(List.of(), violations,
                "ged.core doit rester 100 % autonome (tout couplage SODEPA doit passer par les 8 Ports SPI dans ged.adapters.sodepa)");
    }

    @Test
    @DisplayName("aucun passe-droit implicite (isAdmin, admin_maker, admin_checker) n'existe dans ged.core ni ged.adapters")
    void gedContainsZeroBackdoorOrAdminBypass() throws IOException {
        List<Path> targets = List.of(
                GED_MODULE_ROOT.resolve("core"),
                GED_MODULE_ROOT.resolve("adapters")
        );
        List<String> violations = new ArrayList<>();

        for (Path root : targets) {
            assertTrue(Files.isDirectory(root), "Répertoire introuvable : " + root);
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path file : walk.filter(p -> p.toString().endsWith(".java")).toList()) {
                    String content = Files.readString(file, StandardCharsets.UTF_8);
                    Matcher matcher = FORBIDDEN_BYPASS.matcher(content);
                    if (matcher.find()) {
                        violations.add(GED_MODULE_ROOT.relativize(file) + " contient : " + matcher.group());
                    }
                }
            }
        }
        assertEquals(List.of(), violations);
    }

    @Test
    @DisplayName("GedCapabilitiesResponse n'expose ni secret, ni URL interne, ni nom de bucket")
    void capabilitiesResponseExposesNoSensitiveFields() {
        List<String> forbiddenFieldTokens = List.of("secret", "password", "token", "key", "bucket", "url", "cron");
        List<String> exposedSensitive = new ArrayList<>();
        for (RecordComponent component : GedCapabilitiesController.GedCapabilitiesResponse.class.getRecordComponents()) {
            String name = component.getName().toLowerCase(Locale.ROOT);
            for (String forbidden : forbiddenFieldTokens) {
                if (name.contains(forbidden)) {
                    exposedSensitive.add(component.getName());
                }
            }
        }
        assertEquals(List.of(), exposedSensitive);
    }
}
