package com.sodepa.erp.dashboard.infrastructure.adapter.regles;

import com.sodepa.erp.dashboard.application.ImportFichesMdm;
import com.sodepa.erp.dashboard.infrastructure.entities.FamilleReferentielEntity;
import com.sodepa.erp.dashboard.infrastructure.entities.FicheReferentielVersionEntity;
import com.sodepa.erp.dashboard.infrastructure.entities.ModeleDocumentNumMasqueEntity;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import static com.sodepa.erp.share.doublons.RegleSimple.vide;
import static com.sodepa.erp.share.doublons.RequetesDoublon.colonnes;
import static com.sodepa.erp.share.doublons.RequetesDoublon.parCle;

/**
 * Référentiels de configuration créés sous circuit : famille de référentiel
 * MDM et modèle de document officiel.
 *
 * <ul>
 *   <li>Famille : code attribué à la création réelle ({@code FR-AAAA-NNNN}) ;
 *   même libellé, doublon probable.</li>
 *   <li>Modèle de document : son code ({@code DOC_…}) se saisit, car les
 *   demandes de numérotation le nomment ; unique en base, doublon certain.</li>
 * </ul>
 */
@Configuration
public class ReglesCreationMdm {

    public static final String FAMILLE = "FAMILLE_REFERENTIEL";
    public static final String MODELE_DOCUMENT = "MODELE_DOCUMENT";
    public static final String FICHE = "FICHE_MDM";
    public static final String IMPORT = "IMPORT_FICHES_MDM";

    private final JdbcTemplate jdbc;

    public ReglesCreationMdm(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Bean
    public RegleSimple<FamilleReferentielEntity> regleCreationFamilleReferentiel() {
        return new RegleSimple<>(FAMILLE, FamilleReferentielEntity.class,
                (f, c) -> {
                    obligatoire(c, "libelle", f.getLibelle(), "Le libellé de la famille est obligatoire.");
                    obligatoire(c, "sousDomaine", f.getSousDomaine(), "Le sous-domaine est obligatoire.");
                    if (vide(f.getProprietaireMetier())) {
                        c.refuser("proprietaireMetier", "CHAMP_OBLIGATOIRE",
                                "Le propriétaire métier est obligatoire pour toute famille de référentiel (CA-REF-001-02).");
                    } else if ("CELLULE_INFORMATIQUE".equalsIgnoreCase(f.getProprietaireMetier().strip())) {
                        c.refuser("proprietaireMetier", "PROPRIETAIRE_INTERDIT",
                                "La Cellule Informatique administre mais ne peut pas être propriétaire métier (RG-REF-027).");
                    }
                    if (!vide(f.getCodeFamilleParente())) {
                        Integer n = jdbc.queryForObject("SELECT count(*) FROM ref_mdm_familles WHERE upper(code) = upper(?)",
                                Integer.class, f.getCodeFamilleParente().strip());
                        if (n == null || n == 0) {
                            c.refuser("codeFamilleParente", "FAMILLE_INTROUVABLE", "La famille parente n'existe pas (CA-REF-001-03).");
                        }
                    }
                },
                f -> vide(f.getLibelle()) ? null
                        : CleDoublon.probable("libelle", "libellé de famille", CleMetier.de(f.getLibelle())),
                parCle(jdbc, "ref_mdm_familles", "code || ' — ' || libelle", colonnes("libelle")));
    }

    @Bean
    public RegleSimple<ModeleDocumentNumMasqueEntity> regleCreationModeleDocument() {
        return new RegleSimple<>(MODELE_DOCUMENT, ModeleDocumentNumMasqueEntity.class,
                (f, c) -> {
                    obligatoire(c, "codeModele", f.getCodeModele(), "Le code du modèle est obligatoire.");
                    obligatoire(c, "intitule", f.getIntitule(), "L'intitulé du modèle est obligatoire.");
                    obligatoire(c, "typeDocument", f.getTypeDocument(), "Le type de document est obligatoire.");
                    obligatoire(c, "masqueNumerotation", f.getMasqueNumerotation(), "Le masque de numérotation est obligatoire.");
                },
                f -> vide(f.getCodeModele()) ? null
                        : CleDoublon.certaine("codeModele", "code de modèle", CleMetier.de(f.getCodeModele())),
                parCle(jdbc, "ref_modeles_documents_masques", "code_modele || ' — ' || intitule", colonnes("code_modele")));
    }

    /**
     * Fiche de référentiel : une nouvelle fiche ressemble à une autre de la
     * même famille par son libellé, doublon probable. Une soumission qui
     * reprend le code d'une fiche existante en crée une nouvelle version :
     * aucune clé alors. Le code, laissé vide, est attribué par le masque de
     * la famille ; saisi, il doit respecter ce masque (CA-REF-003-03).
     */
    @Bean
    public RegleSimple<FicheReferentielVersionEntity> regleCreationFicheMdm() {
        return new RegleSimple<>(FICHE, FicheReferentielVersionEntity.class,
                (f, c) -> {
                    obligatoire(c, "libelle", f.getLibelle(), "Le libellé de la fiche est obligatoire.");
                    controlerFamille(c, f.getCodeFamille(), f.getCodeFiche());
                },
                f -> vide(f.getCodeFamille()) || vide(f.getLibelle()) || ficheExiste(f.getCodeFamille(), f.getCodeFiche()) ? null
                        : CleDoublon.probable("libelle", "libellé de fiche dans cette famille",
                        CleMetier.de(f.getCodeFamille(), f.getLibelle())),
                cle -> jdbc.query("SELECT DISTINCT ON (upper(code_fiche)) CAST(id AS varchar), code_fiche || ' — ' || libelle "
                                + "FROM ref_mdm_fiches_versions WHERE sodepa_cle(code_famille) || '|' || sodepa_cle(libelle) = ? "
                                + "ORDER BY upper(code_fiche), numero_version DESC",
                        (rs, i) -> new Object[]{rs.getString(1), rs.getString(2)}, cle));
    }

    /**
     * Import en masse : la famille doit exister et le lot compter une ligne.
     * Les lignes se contrôlent une à une par la règle de la fiche, au rapport
     * d'import : une ligne refusée ou ressemblante (sans motif) est rejetée
     * sans bloquer les autres (F-REF-007).
     */
    @Bean
    public RegleSimple<ImportFichesMdm> regleImportFichesMdm() {
        return new RegleSimple<>(IMPORT, ImportFichesMdm.class,
                (f, c) -> {
                    if (vide(f.codeFamille())) {
                        c.refuser("codeFamille", "CHAMP_OBLIGATOIRE", "La famille est obligatoire.");
                    } else if (!familleExiste(f.codeFamille())) {
                        c.refuser("codeFamille", "FAMILLE_INTROUVABLE", "Cette famille de référentiel n'existe pas.");
                    }
                    if (f.lignes() == null || f.lignes().isEmpty()) {
                        c.refuser("lignes", "CHAMP_OBLIGATOIRE", "L'import doit compter au moins une ligne.");
                    }
                },
                f -> null,
                cle -> java.util.List.of());
    }

    private void controlerFamille(Constats c, String codeFamille, String codeFiche) {
        if (vide(codeFamille)) {
            c.refuser("codeFamille", "CHAMP_OBLIGATOIRE", "La famille est obligatoire.");
            return;
        }
        java.util.List<String> masques = jdbc.queryForList(
                "SELECT regex_validation_code FROM ref_mdm_familles WHERE upper(code) = upper(?)", String.class, codeFamille.strip());
        if (masques.isEmpty()) {
            c.refuser("codeFamille", "FAMILLE_INTROUVABLE", "Cette famille de référentiel n'existe pas.");
            return;
        }
        String masque = masques.get(0);
        if (!vide(codeFiche) && !vide(masque) && !respecte(masque, codeFiche.strip())) {
            c.refuser("codeFiche", "CODE_NON_CONFORME",
                    "Le code ne respecte pas le masque de la famille (" + masque + ") (CA-REF-003-03).");
        }
    }

    private static boolean respecte(String masque, String code) {
        try {
            return java.util.regex.Pattern.matches(masque, code);
        } catch (java.util.regex.PatternSyntaxException e) {
            return true;
        }
    }

    private boolean familleExiste(String codeFamille) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM ref_mdm_familles WHERE upper(code) = upper(?))", Boolean.class, codeFamille.strip()));
    }

    private boolean ficheExiste(String codeFamille, String codeFiche) {
        return !vide(codeFiche) && Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM ref_mdm_fiches_versions WHERE upper(code_famille) = upper(?) AND upper(code_fiche) = upper(?))",
                Boolean.class, codeFamille.strip(), codeFiche.strip()));
    }

    private static void obligatoire(Constats c, String champ, String valeur, String message) {
        if (vide(valeur)) {
            c.refuser(champ, "CHAMP_OBLIGATOIRE", message);
        }
    }
}
