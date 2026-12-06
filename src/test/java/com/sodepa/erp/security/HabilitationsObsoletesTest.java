package com.sodepa.erp.security;

import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Une habilitation que rien ne contrôle est obsolète : elle encombre l'écran
 * d'attribution et laisse croire qu'elle ouvre quelque chose. Le projet étant
 * en développement, on la supprime au lieu de la reprendre sous une autre
 * forme.
 * <p>
 * Ce test sert de garde-fou : toute valeur de {@link Permissions} doit être
 * exigée par au moins une route ({@code @PreAuthorize}) ou un service
 * ({@code hasPermission}). Il vérifie aussi que le changelog 43.0 efface
 * exactement ce qui a quitté l'énumération.
 * </p>
 */
class HabilitationsObsoletesTest {

    private static final Path SOURCES = Path.of("src/main/java");

    /**
     * Fichiers qui citent toutes les permissions sans en contrôler aucune :
     * l'énumération, le catalogue, les seeders (et le bootstrap) qui les
     * attribuent.
     */
    private static boolean attribueSansControler(Path fichier) {
        String nom = fichier.getFileName().toString();
        return nom.equals("Permissions.java") || nom.equals("PermissionCatalogService.java")
                || nom.endsWith("Seeder.java") || nom.equals("BootstrapInitializationService.java");
    }

    @Test
    @DisplayName("chaque permission est contrôlée par au moins une route ou un service")
    void chaquePermissionEstControlee() throws IOException {
        StringBuilder sources = new StringBuilder();
        try (Stream<Path> fichiers = Files.walk(SOURCES)) {
            for (Path fichier : fichiers.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !attribueSansControler(p)).toList()) {
                sources.append(Files.readString(fichier, StandardCharsets.UTF_8)).append('\n');
            }
        }
        String code = sources.toString();
        List<String> sansControle = Arrays.stream(Permissions.values()).map(Enum::name)
                .filter(nom -> !Pattern.compile("Permissions\\." + nom + "\\b|['\"]" + nom + "['\"]").matcher(code).find())
                .toList();
        assertEquals(List.of(), sansControle,
                "permissions qu'aucune route ni aucun service n'exige : à supprimer (énumération, seeders, "
                        + "catalogue, changelog d'effacement), ou à exiger là où elles doivent l'être");
    }

    @Test
    @DisplayName("43.0-01 efface les mêmes permissions des quatre tables, toutes absentes de l'énumération")
    void effacementDesPermissions() throws Exception {
        List<String> requetes = requetes("43.0-01-effacer-permissions-obsoletes");
        assertEquals(List.of("poste_permissions", "utilisateur_permissions", "iam_profil_permissions",
                "derogations_permissions"), requetes.stream().map(HabilitationsObsoletesTest::table).toList());
        Set<String> premiere = cites(requetes.getFirst());
        for (String requete : requetes) {
            assertEquals(premiere, cites(requete), requete);
        }
        assertEquals(31, premiere.size());
        for (String nom : premiere) {
            assertThrows(IllegalArgumentException.class, () -> Permissions.valueOf(nom), nom + " existe encore");
        }
        // Les permissions budgétaires vivantes ne sont pas touchées.
        assertFalse(premiere.contains(Permissions.ENGAGE_BUDGET.name()));
        assertFalse(premiere.contains(Permissions.BUDGET_CLOTURE_EXERCICE.name()));
    }

    @Test
    @DisplayName("43.0-02 efface les profils de l'ancien budget, que le seeder ne crée plus")
    void effacementDesProfils() throws Exception {
        List<String> requetes = requetes("43.0-02-effacer-profils-ancien-budget");
        assertEquals(List.of("iam_profil_permissions", "iam_affectations_profils", "iam_profils_postes",
                "iam_profils_fonctionnels"), requetes.stream().map(HabilitationsObsoletesTest::table).toList());
        Set<String> profils = cites(requetes.getFirst());
        assertEquals(6, profils.size());
        for (String requete : requetes) {
            assertEquals(profils, cites(requete), requete);
        }
        String seeder = Files.readString(SOURCES.resolve(
                "com/sodepa/erp/authorisation/infrastructure/seeder/Ref05Ref06Ref07Seeder.java"), StandardCharsets.UTF_8);
        for (String profil : profils) {
            assertFalse(seeder.contains("\"" + profil + "\""), profil + " est encore semé");
        }
    }

    @Test
    @DisplayName("44.0-01 efface des quatre tables les permissions que la comptabilité générale n'exige plus")
    void effacementComptabiliteGenerale() throws Exception {
        List<String> requetes = requetes("44.0-01-effacer-permissions-comptabilite");
        assertEquals(List.of("poste_permissions", "utilisateur_permissions", "iam_profil_permissions",
                "derogations_permissions"), requetes.stream().map(HabilitationsObsoletesTest::table).toList());
        for (String requete : requetes) {
            assertEquals(Set.of("INIT_UPDATE_ECRITURE", "GET_FULL_ECRITURE_INFO", "VALIDATE_OR_REJECT_RELEVE_BANCAIRE"),
                    cites(requete), requete);
        }
        for (String nom : cites(requetes.getFirst())) {
            assertThrows(IllegalArgumentException.class, () -> Permissions.valueOf(nom), nom + " existe encore");
        }
    }

    @Test
    @DisplayName("45.0-01 efface des quatre tables la permission que les notifications n'exigent plus")
    void effacementNotifications() throws Exception {
        List<String> requetes = requetes("45.0-01-effacer-permission-notifications");
        assertEquals(List.of("poste_permissions", "utilisateur_permissions", "iam_profil_permissions",
                "derogations_permissions"), requetes.stream().map(HabilitationsObsoletesTest::table).toList());
        for (String requete : requetes) {
            assertEquals(Set.of("VALIDATE_NOTIFICATION"), cites(requete), requete);
        }
        assertThrows(IllegalArgumentException.class, () -> Permissions.valueOf("VALIDATE_NOTIFICATION"));
    }

    @Test
    @DisplayName("46.0-01 efface des quatre tables la permission que l'organigramme n'exige plus")
    void effacementOrganigramme() throws Exception {
        List<String> requetes = requetes("46.0-01-effacer-permission-organigramme");
        assertEquals(List.of("poste_permissions", "utilisateur_permissions", "iam_profil_permissions",
                "derogations_permissions"), requetes.stream().map(HabilitationsObsoletesTest::table).toList());
        for (String requete : requetes) {
            assertEquals(Set.of("DELETE_UNITE"), cites(requete), requete);
        }
        assertThrows(IllegalArgumentException.class, () -> Permissions.valueOf("DELETE_UNITE"));
    }

    private static String table(String requete) {
        Matcher m = Pattern.compile("DELETE FROM (\\w+)").matcher(requete);
        assertTrue(m.find(), requete);
        return m.group(1);
    }

    private static Set<String> cites(String requete) {
        return Pattern.compile("'([A-Z0-9_]+)'").matcher(requete).results()
                .map(r -> r.group(1)).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Requêtes SQL du changeSet, dans l'ordre ; le fichier se lit dans l'identifiant (« 44.0-01-… » → 44.0). */
    @SuppressWarnings("unchecked")
    static List<String> requetes(String id) throws Exception {
        String fichier = "/db/changelog/db-changelog-" + id.substring(0, id.indexOf('-')) + ".yaml";
        try (InputStream in = HabilitationsObsoletesTest.class.getResourceAsStream(fichier)) {
            Map<String, Object> racine = new Yaml().load(in);
            for (Map<String, Object> entree : (List<Map<String, Object>>) racine.get("databaseChangeLog")) {
                Map<String, Object> changeSet = (Map<String, Object>) entree.get("changeSet");
                if (id.equals(changeSet.get("id"))) {
                    List<String> requetes = new ArrayList<>();
                    for (Map<String, Object> change : (List<Map<String, Object>>) changeSet.get("changes")) {
                        requetes.add((String) ((Map<String, Object>) change.get("sql")).get("sql"));
                    }
                    return requetes;
                }
            }
        }
        throw new IllegalArgumentException("ChangeSet introuvable : " + id);
    }
}
