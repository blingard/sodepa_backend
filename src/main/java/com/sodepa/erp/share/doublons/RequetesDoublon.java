package com.sodepa.erp.share.doublons;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.function.Function;

/**
 * Requêtes de ressemblance écrites en SQL, pour les règles de création des
 * référentiels ({@link RegleSimple}) : chacune rend [identifiant, libellé].
 */
public final class RequetesDoublon {

    private RequetesDoublon() {
    }

    /**
     * Fiches dont la clé, calculée en SQL comme {@link CleMetier} la calcule
     * (avec {@code sodepa_cle}), vaut la clé du formulaire.
     *
     * @param table   table de l'entité
     * @param libelle expression SQL du libellé montré (ex. {@code code || ' — ' || nom})
     * @param cle     expression SQL de la clé (ex. {@code sodepa_cle(nom) || '|' || sodepa_cle(parent_code)})
     */
    public static Function<String, List<Object[]>> parCle(JdbcTemplate jdbc, String table, String libelle, String cle) {
        String sql = "SELECT CAST(id AS varchar), " + libelle + " FROM " + table + " WHERE " + cle + " = ?";
        return valeur -> jdbc.query(sql, (rs, i) -> new Object[]{rs.getString(1), rs.getString(2)}, valeur);
    }

    /** Clé SQL de plusieurs colonnes, séparées comme {@link CleMetier#de}. */
    public static String colonnes(String... colonnes) {
        return String.join(" || '|' || ", java.util.Arrays.stream(colonnes).map(c -> "sodepa_cle(" + c + ")").toList());
    }
}
