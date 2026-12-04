package com.sodepa.erp.authorisation.application;

import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Première attribution des permissions propres (lot 3) : la table Java,
 * appliquée par les seeders, et sa copie SQL du changelog 43.0, appliquée aux
 * bases existantes, doivent dire la même chose.
 */
class RepriseDesDetournementsTest {

    private static final Set<Permissions> PROPRES = EnumSet.of(
            Permissions.VIEW_REGIE, Permissions.MANAGE_OBJECTIF_UNITE,
            Permissions.CREATE_SITE_EXPLOITATION, Permissions.VALIDATE_SITE_EXPLOITATION,
            Permissions.CREATE_REFERENTIEL_TECHNIQUE, Permissions.VIEW_DOCUMENT_GED,
            Permissions.ARCHIVE_DOCUMENT_GED, Permissions.SIGN_DOCUMENT_GED, Permissions.DELETE_DOCUMENT_GED);

    @Test
    @DisplayName("le DAF qui signe les approvisionnements garde la lecture des régies")
    void transmetLaLecture() {
        Set<Permissions> complete = RepriseDesDetournements.completer(Set.of(Permissions.SIGNER_DAF_APPROVISIONNEMENT));
        assertEquals(EnumSet.of(Permissions.SIGNER_DAF_APPROVISIONNEMENT, Permissions.VIEW_REGIE), complete);
    }

    @Test
    @DisplayName("qui crée des bovins garde les sites (proposition) et le référentiel technique, pas la validation des sites")
    void bovinsVersReferentiel() {
        Set<Permissions> complete = RepriseDesDetournements.completer(Set.of(Permissions.CREATE_BOVIN));
        assertTrue(complete.contains(Permissions.CREATE_SITE_EXPLOITATION));
        assertTrue(complete.contains(Permissions.CREATE_REFERENTIEL_TECHNIQUE));
        assertFalse(complete.contains(Permissions.VALIDATE_SITE_EXPLOITATION));
    }

    @Test
    @DisplayName("les permissions de l'ancien budget ne transmettent rien")
    void ancienBudgetNeTransmetRien() {
        Set<Permissions> budget = EnumSet.of(Permissions.VIEW_BUDGET, Permissions.CREATE_BUDGET_PLAN,
                Permissions.UPDATE_BUDGET_PLAN, Permissions.VALIDATE_BUDGET_PLAN);
        assertEquals(budget, RepriseDesDetournements.completer(budget));
        RepriseDesDetournements.table().values().forEach(anciennes ->
                assertTrue(anciennes.stream().noneMatch(budget::contains)));
    }

    @Test
    @DisplayName("ensemble vide ou absent : rien, et un ensemble modifiable")
    void vide() {
        assertTrue(RepriseDesDetournements.completer(null).isEmpty());
        Set<Permissions> resultat = RepriseDesDetournements.completer(List.of());
        assertTrue(resultat.isEmpty());
        resultat.add(Permissions.VIEW_REGIE);
    }

    @Test
    @DisplayName("chaque permission propre est transmise, et aucune ne transmet une autre propre")
    void tableCompleteEtSansCascade() {
        assertEquals(PROPRES, RepriseDesDetournements.table().keySet());
        RepriseDesDetournements.table().values().forEach(anciennes ->
                assertTrue(anciennes.stream().noneMatch(PROPRES::contains)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"43.0-01-reprise-poste-permissions", "43.0-02-reprise-utilisateur-permissions",
            "43.0-03-reprise-iam-profil-permissions"})
    @DisplayName("le changelog 43.0 recopie exactement la table Java")
    void changelogConcordeAvecLaTable(String changeSetId) throws Exception {
        Set<String> attendues = new TreeSet<>();
        RepriseDesDetournements.table().forEach((propre, anciennes) ->
                anciennes.forEach(ancienne -> attendues.add(propre.name() + " <- " + ancienne.name())));

        Set<String> lues = new TreeSet<>();
        Matcher m = Pattern.compile("\\('([A-Z_]+)',\\s*'([A-Z_]+)'\\)").matcher(sqlDuChangeSet(changeSetId));
        while (m.find()) {
            lues.add(m.group(1) + " <- " + m.group(2));
        }
        assertEquals(attendues, lues);
    }

    @Test
    @DisplayName("le catalogue range les nouvelles permissions dans leur domaine")
    void domainesDuCatalogue() {
        Map<String, String> domaines = new java.util.HashMap<>();
        new PermissionCatalogService().listAll(null).forEach(p -> domaines.put(p.code(), p.domaine()));
        assertEquals("TRESORERIE", domaines.get("VIEW_REGIE"));
        assertEquals("ORGANIGRAMME", domaines.get("MANAGE_OBJECTIF_UNITE"));
        assertEquals("REFERENTIELS", domaines.get("CREATE_SITE_EXPLOITATION"));
        assertEquals("REFERENTIELS", domaines.get("VALIDATE_SITE_EXPLOITATION"));
        assertEquals("REFERENTIELS", domaines.get("CREATE_REFERENTIEL_TECHNIQUE"));
        for (String ged : List.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED", "SIGN_DOCUMENT_GED", "DELETE_DOCUMENT_GED")) {
            assertEquals("GED", domaines.get(ged), ged);
        }
        // Les règles ajoutées ne déplacent pas les permissions existantes.
        assertEquals("TRESORERIE", domaines.get("CREATE_DEPENSE_REGIE"));
        assertEquals("PASTORAL", domaines.get("CREATE_BOVIN"));
        assertEquals("ORGANIGRAMME", domaines.get("CREATE_UNITE"));
    }

    @SuppressWarnings("unchecked")
    static String sqlDuChangeSet(String id) throws Exception {
        try (InputStream in = RepriseDesDetournementsTest.class.getResourceAsStream("/db/changelog/db-changelog-43.0.yaml")) {
            Map<String, Object> racine = new Yaml().load(in);
            for (Map<String, Object> entree : (List<Map<String, Object>>) racine.get("databaseChangeLog")) {
                Map<String, Object> changeSet = (Map<String, Object>) entree.get("changeSet");
                if (id.equals(changeSet.get("id"))) {
                    Map<String, Object> change = ((List<Map<String, Object>>) changeSet.get("changes")).get(0);
                    return (String) ((Map<String, Object>) change.get("sql")).get("sql");
                }
            }
        }
        throw new IllegalArgumentException("ChangeSet introuvable : " + id);
    }
}
