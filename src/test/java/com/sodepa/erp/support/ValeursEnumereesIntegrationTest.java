package com.sodepa.erp.support;

import jakarta.persistence.EntityManager;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le schéma ne porte aucune valeur qu'une énumération Java ne sait pas lire
 * (#212).
 *
 * <p>Une colonne {@code @Enumerated(EnumType.STRING)} est un texte libre pour
 * PostgreSQL : rien n'empêche un changelog d'y écrire un nom que
 * l'énumération ne connaît pas. Hibernate échoue alors à lire toute la ligne,
 * et l'erreur ne paraît qu'à l'usage, loin de sa cause : le changelog 24.0
 * donnait à {@code workflows_etapes_definitions.mode_action_validation} la
 * valeur par défaut {@code OPTIONNEL_FICHIER_OU_CHAMPS}, et le recrutement
 * répondait 500 parce que le circuit ne se chargeait plus.</p>
 *
 * <p>Le test parcourt toutes les colonnes d'énumération des entités, sans
 * liste à tenir : la valeur par défaut posée par les changelogs et les
 * valeurs qu'ils ont insérées doivent être des noms de l'énumération.</p>
 */
class ValeursEnumereesIntegrationTest extends PostgresIntegrationTest {

    /** {@code 'VALEUR'::character varying} : la seule forme de défaut qui soit un nom. */
    private static final Pattern DEFAUT_LITTERAL = Pattern.compile("^'((?:[^']|'')*)'(::.*)?$");

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    /** Colonne texte d'une entité, lue comme une énumération. */
    private record ColonneEnumeree(String table, String colonne, Class<?> enumeration) {
        Set<String> noms() {
            return Arrays.stream(enumeration.getEnumConstants()).map(c -> ((Enum<?>) c).name())
                    .collect(Collectors.toCollection(TreeSet::new));
        }

        @Override
        public String toString() {
            return table + "." + colonne + " (" + enumeration.getSimpleName() + ")";
        }
    }

    /**
     * Colonnes d'énumération stockées en texte, telles que les entités les
     * déclarent. Les énumérations passées par un convertisseur sont écartées :
     * ce qu'elles écrivent n'est pas forcément le nom de la constante.
     */
    private List<ColonneEnumeree> colonnesEnumerees() {
        Map<String, ColonneEnumeree> colonnes = new LinkedHashMap<>();
        em.getEntityManagerFactory().unwrap(SessionFactoryImplementor.class).getMappingMetamodel()
                .forEachEntityDescriptor(entite -> entite.forEachSelectable((i, selection) -> {
                    var jdbcMapping = selection.getJdbcMapping();
                    Class<?> type = jdbcMapping.getJavaTypeDescriptor().getJavaTypeClass();
                    if (!type.isEnum() || jdbcMapping.getValueConverter() != null || selection.isFormula()) {
                        return;
                    }
                    String table = nomSql(selection.getContainingTableExpression());
                    String colonne = nomSql(selection.getSelectionExpression());
                    colonnes.putIfAbsent(table + "." + colonne, new ColonneEnumeree(table, colonne, type));
                }));
        return new ArrayList<>(colonnes.values());
    }

    private static String nomSql(String expression) {
        String nom = expression.substring(expression.lastIndexOf('.') + 1);
        return nom.replace("\"", "").toLowerCase(Locale.ROOT);
    }

    /** Type et valeur par défaut de la colonne, ou {@code null} si elle n'existe pas. */
    private Map<String, Object> description(ColonneEnumeree c) {
        List<Map<String, Object>> lignes = jdbc.queryForList(
                "SELECT data_type, column_default FROM information_schema.columns "
                        + "WHERE table_schema = current_schema() AND table_name = ? AND column_name = ?",
                c.table(), c.colonne());
        return lignes.isEmpty() ? null : lignes.get(0);
    }

    @Test
    @DisplayName("les entités déclarent des colonnes d'énumération en texte : le parcours en trouve")
    void leParcoursTrouveLesColonnes() {
        List<ColonneEnumeree> colonnes = colonnesEnumerees();

        assertTrue(colonnes.stream().anyMatch(c -> c.table().equals("workflows_etapes_definitions")
                        && c.colonne().equals("mode_action_validation")),
                "la colonne du #212 doit être parcourue : " + colonnes);
    }

    @Test
    @DisplayName("aucune valeur par défaut ni aucune valeur insérée par les changelogs n'est inconnue de son énumération")
    void aucuneValeurInconnue() {
        List<String> ecarts = new ArrayList<>();

        for (ColonneEnumeree c : colonnesEnumerees()) {
            Map<String, Object> description = description(c);
            if (description == null) {
                continue;
            }
            String type = String.valueOf(description.get("data_type"));
            if (!type.equals("character varying") && !type.equals("text") && !type.equals("character")) {
                continue;
            }
            Set<String> noms = c.noms();

            Object defaut = description.get("column_default");
            if (defaut != null) {
                Matcher m = DEFAUT_LITTERAL.matcher(defaut.toString());
                if (m.matches() && !noms.contains(m.group(1).replace("''", "'"))) {
                    ecarts.add(c + " : valeur par défaut « " + m.group(1) + " »");
                }
            }

            List<String> valeurs = jdbc.queryForList(
                    "SELECT DISTINCT \"" + c.colonne() + "\" FROM \"" + c.table() + "\" WHERE \"" + c.colonne() + "\" IS NOT NULL",
                    String.class);
            for (String valeur : valeurs) {
                if (!noms.contains(valeur)) {
                    ecarts.add(c + " : valeur « " + valeur + " » en base");
                }
            }
        }

        assertTrue(ecarts.isEmpty(), "valeurs illisibles par Hibernate :\n" + String.join("\n", ecarts));
    }
}
