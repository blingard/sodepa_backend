package com.sodepa.erp.pastoral.infrastructure.adapter.regles;

import com.sodepa.erp.pastoral.infrastructure.entities.CatalogueProduitAnimalEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.EspeceAnimaleEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.LocaliteGeographiqueEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.RaceAnimaleEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.ReferentielAbattageTransformationEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.ReferentielSanitaireVeterinaireEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.RegleConversionUniteEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.SiteExploitationEntity;
import com.sodepa.erp.pastoral.infrastructure.entities.UniteMesureEntity;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.Set;

import static com.sodepa.erp.share.doublons.RegleSimple.vide;
import static com.sodepa.erp.share.doublons.RequetesDoublon.colonnes;
import static com.sodepa.erp.share.doublons.RequetesDoublon.parCle;

/**
 * Créations du référentiel technique (F-REF-012 à 016), chacune sous son
 * circuit : références vérifiées en base, doublon probable sur ce qui désigne
 * la même chose dans la vie réelle, doublon certain là où un code saisi est
 * unique en base (code d'espèce, code d'unité de mesure) ou là où la
 * spécification interdit le doublon (désignation d'un produit, CA-REF-014-02).
 *
 * <p>Les codes des autres fiches (localité, site, race, produit, élément
 * sanitaire, norme d'abattage) sont attribués à la création réelle.</p>
 */
@Configuration
public class ReglesCreationReferentielTechnique {

    public static final String LOCALITE = "LOCALITE";
    public static final String SITE = "SITE_EXPLOITATION";
    public static final String ESPECE = "ESPECE_ANIMALE";
    public static final String RACE = "RACE_ANIMALE";
    public static final String PRODUIT = "PRODUIT_ANIMAL";
    public static final String SANITAIRE = "ELEMENT_SANITAIRE";
    public static final String ABATTAGE = "NORME_ABATTAGE";
    public static final String UNITE_MESURE = "UNITE_MESURE";
    public static final String CONVERSION = "CONVERSION_UNITE";

    private static final Set<String> DIMENSIONS_CONDITIONNABLES = Set.of("MASSE_POIDS", "VOLUME", "EFFECTIF_UNITE", "CONDITIONNEMENT");

    private final JdbcTemplate jdbc;

    public ReglesCreationReferentielTechnique(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Bean
    public RegleSimple<LocaliteGeographiqueEntity> regleCreationLocalite() {
        return new RegleSimple<>(LOCALITE, LocaliteGeographiqueEntity.class,
                (f, c) -> {
                    obligatoire(c, "nom", f.getNom(), "Le nom de la localité est obligatoire.");
                    obligatoire(c, "niveauAdministratif", f.getNiveauAdministratif(), "Le niveau administratif est obligatoire.");
                    if (!vide(f.getParentCode()) && !existe("ref_geo_localites", f.getParentCode())) {
                        c.refuser("parentCode", "LOCALITE_INTROUVABLE", "La localité parente n'existe pas.");
                    }
                },
                f -> vide(f.getNom()) ? null : CleDoublon.probable("nom", "nom, niveau et localité parente",
                        CleMetier.de(f.getNom(), f.getNiveauAdministratif(), f.getParentCode())),
                parCle(jdbc, "ref_geo_localites", "code || ' — ' || nom",
                        colonnes("nom", "niveau_administratif", "parent_code")));
    }

    @Bean
    public RegleSimple<SiteExploitationEntity> regleCreationSite() {
        return new RegleSimple<>(SITE, SiteExploitationEntity.class,
                (f, c) -> {
                    obligatoire(c, "nom", f.getNom(), "Le nom du site est obligatoire.");
                    obligatoire(c, "typeSite", f.getTypeSite(), "Le type de site est obligatoire.");
                    if (vide(f.getCodeLocalite())) {
                        c.refuser("codeLocalite", "CHAMP_OBLIGATOIRE",
                                "Le rattachement géographique du site est obligatoire (CA-REF-012-01).");
                    } else if (!existe("ref_geo_localites", f.getCodeLocalite())) {
                        c.refuser("codeLocalite", "LOCALITE_INTROUVABLE", "La localité de rattachement n'existe pas.");
                    }
                },
                f -> vide(f.getNom()) ? null : CleDoublon.probable("nom", "nom du site dans la même localité",
                        CleMetier.de(f.getNom(), f.getCodeLocalite())),
                parCle(jdbc, "ref_sites_exploitation", "code || ' — ' || nom", colonnes("nom", "code_localite")));
    }

    @Bean
    public RegleSimple<EspeceAnimaleEntity> regleCreationEspece() {
        return new RegleSimple<>(ESPECE, EspeceAnimaleEntity.class,
                (f, c) -> {
                    obligatoire(c, "code", f.getCode(), "Le code de l'espèce est obligatoire.");
                    obligatoire(c, "libelle", f.getLibelle(), "Le libellé de l'espèce est obligatoire.");
                },
                f -> vide(f.getCode()) ? null : CleDoublon.certaine("code", "code d'espèce", CleMetier.de(f.getCode())),
                parCle(jdbc, "ref_zoo_especes", "code || ' — ' || libelle", colonnes("code")));
    }

    @Bean
    public RegleSimple<RaceAnimaleEntity> regleCreationRace() {
        return new RegleSimple<>(RACE, RaceAnimaleEntity.class,
                (f, c) -> {
                    obligatoire(c, "nom", f.getNom(), "Le nom de la race est obligatoire.");
                    obligatoire(c, "aptitudePrincipale", f.getAptitudePrincipale(), "L'aptitude principale est obligatoire.");
                    if (vide(f.getCodeEspece()) || !existe("ref_zoo_especes", f.getCodeEspece())) {
                        c.refuser("codeEspece", "ESPECE_INTROUVABLE",
                                "Toute race doit être rattachée à une espèce validée du référentiel zootechnique (CA-REF-013-02).");
                    }
                },
                f -> vide(f.getNom()) ? null : CleDoublon.probable("nom", "nom de race pour la même espèce",
                        CleMetier.de(f.getNom(), f.getCodeEspece())),
                parCle(jdbc, "ref_zoo_races", "code || ' — ' || nom", colonnes("nom", "code_espece")));
    }

    @Bean
    public RegleSimple<CatalogueProduitAnimalEntity> regleCreationProduit() {
        return new RegleSimple<>(PRODUIT, CatalogueProduitAnimalEntity.class,
                (f, c) -> {
                    obligatoire(c, "designation", f.getDesignation(), "La désignation du produit est obligatoire.");
                    obligatoire(c, "categorieProduit", f.getCategorieProduit(), "La catégorie du produit est obligatoire.");
                    obligatoire(c, "modeConservation", f.getModeConservation(), "Le mode de conservation est obligatoire.");
                    if (vide(f.getCodeUniteMesure())) {
                        c.refuser("codeUniteMesure", "CHAMP_OBLIGATOIRE",
                                "L'unité de mesure de base est obligatoire (CA-REF-014-01).");
                    } else if (!existe("ref_unites_mesure", f.getCodeUniteMesure())) {
                        c.refuser("codeUniteMesure", "UNITE_INTROUVABLE", "L'unité de mesure n'existe pas.");
                    }
                    especeConnue(c, f.getCodeEspece());
                },
                // CA-REF-014-02 / RG-REF-002 : deux produits ne portent jamais la même désignation.
                f -> vide(f.getDesignation()) ? null : CleDoublon.certaine("designation", "désignation du produit",
                        CleMetier.de(f.getDesignation())),
                parCle(jdbc, "ref_catalogue_produits", "code || ' — ' || designation", colonnes("designation")));
    }

    @Bean
    public RegleSimple<ReferentielSanitaireVeterinaireEntity> regleCreationElementSanitaire() {
        return new RegleSimple<>(SANITAIRE, ReferentielSanitaireVeterinaireEntity.class,
                (f, c) -> {
                    obligatoire(c, "intitule", f.getIntitule(), "L'intitulé est obligatoire.");
                    obligatoire(c, "typeElement", f.getTypeElement(), "Le type d'élément est obligatoire.");
                    if (f.getDelaiAttenteAbattageJours() != null && f.getDelaiAttenteAbattageJours() < 0) {
                        c.refuser("delaiAttenteAbattageJours", "VALEUR_INVALIDE",
                                "Le délai d'attente avant abattage ne peut pas être négatif.");
                    }
                    especeConnue(c, f.getCodeEspece());
                },
                f -> vide(f.getIntitule()) ? null : CleDoublon.probable("intitule", "intitulé, type et espèce",
                        CleMetier.de(f.getIntitule(), f.getTypeElement(), f.getCodeEspece())),
                parCle(jdbc, "ref_sanitaire_veterinaire", "code || ' — ' || intitule",
                        colonnes("intitule", "type_element", "code_espece")));
    }

    @Bean
    public RegleSimple<ReferentielAbattageTransformationEntity> regleCreationNormeAbattage() {
        return new RegleSimple<>(ABATTAGE, ReferentielAbattageTransformationEntity.class,
                (f, c) -> {
                    obligatoire(c, "libelle", f.getLibelle(), "Le libellé de la norme est obligatoire.");
                    obligatoire(c, "typeNorme", f.getTypeNorme(), "Le type de norme est obligatoire.");
                    especeConnue(c, f.getCodeEspece());
                    if (!vide(f.getCodeRace()) && !existe("ref_zoo_races", f.getCodeRace())) {
                        c.refuser("codeRace", "RACE_INTROUVABLE", "La race désignée n'existe pas.");
                    }
                },
                f -> vide(f.getLibelle()) ? null : CleDoublon.probable("libelle", "libellé, type de norme et espèce",
                        CleMetier.de(f.getLibelle(), f.getTypeNorme(), f.getCodeEspece())),
                parCle(jdbc, "ref_abattage_transformation", "code || ' — ' || libelle",
                        colonnes("libelle", "type_norme", "code_espece")));
    }

    @Bean
    public RegleSimple<UniteMesureEntity> regleCreationUniteMesure() {
        return new RegleSimple<>(UNITE_MESURE, UniteMesureEntity.class,
                (f, c) -> {
                    obligatoire(c, "code", f.getCode(), "Le code de l'unité de mesure est obligatoire.");
                    obligatoire(c, "libelle", f.getLibelle(), "Le libellé de l'unité est obligatoire.");
                    obligatoire(c, "symbole", f.getSymbole(), "Le symbole de l'unité est obligatoire.");
                    obligatoire(c, "dimensionPhysique", f.getDimensionPhysique(), "La dimension physique est obligatoire.");
                },
                f -> vide(f.getCode()) ? null : CleDoublon.certaine("code", "code d'unité de mesure", CleMetier.de(f.getCode())),
                parCle(jdbc, "ref_unites_mesure", "code || ' — ' || libelle", colonnes("code")));
    }

    @Bean
    public RegleSimple<RegleConversionUniteEntity> regleCreationConversion() {
        return new RegleSimple<>(CONVERSION, RegleConversionUniteEntity.class,
                (f, c) -> {
                    if (f.getFacteurMultiplication() == null || f.getFacteurMultiplication().compareTo(BigDecimal.ZERO) <= 0) {
                        c.refuser("facteurMultiplication", "VALEUR_INVALIDE",
                                "Le facteur multiplicatif de conversion doit être strictement positif.");
                    }
                    String source = dimension(f.getCodeUniteSource());
                    String cible = dimension(f.getCodeUniteCible());
                    if (source == null) {
                        c.refuser("codeUniteSource", "UNITE_INTROUVABLE", "L'unité source n'existe pas.");
                    }
                    if (cible == null) {
                        c.refuser("codeUniteCible", "UNITE_INTROUVABLE", "L'unité cible n'existe pas.");
                    }
                    if (source != null && cible != null && !source.equals(cible)
                            && !(source.equals("CONDITIONNEMENT") && DIMENSIONS_CONDITIONNABLES.contains(cible))
                            && !(cible.equals("CONDITIONNEMENT") && DIMENSIONS_CONDITIONNABLES.contains(source))) {
                        c.refuser("codeUniteCible", "CONVERSION_INCOHERENTE",
                                "Conversion incohérente (CA-REF-016-02) : les dimensions " + source + " et " + cible
                                        + " sont incompatibles.");
                    }
                    if (!vide(f.getCodeProduitSpecifique()) && !existe("ref_catalogue_produits", f.getCodeProduitSpecifique())) {
                        c.refuser("codeProduitSpecifique", "PRODUIT_INTROUVABLE", "Le produit désigné n'existe pas.");
                    }
                },
                f -> vide(f.getCodeUniteSource()) || vide(f.getCodeUniteCible()) ? null
                        : CleDoublon.probable("codeUniteCible", "conversion entre les mêmes unités pour le même produit",
                        CleMetier.de(f.getCodeUniteSource(), f.getCodeUniteCible(), f.getCodeProduitSpecifique())),
                parCle(jdbc, "ref_conversions_unites",
                        "code_unite_source || ' → ' || code_unite_cible || ' × ' || facteur_multiplication",
                        colonnes("code_unite_source", "code_unite_cible", "code_produit_specifique")));
    }

    private void especeConnue(Constats c, String codeEspece) {
        if (!vide(codeEspece) && !existe("ref_zoo_especes", codeEspece)) {
            c.refuser("codeEspece", "ESPECE_INTROUVABLE", "L'espèce désignée n'existe pas.");
        }
    }

    private boolean existe(String table, String code) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE upper(code) = upper(?)",
                Integer.class, code.strip());
        return n != null && n > 0;
    }

    private String dimension(String code) {
        if (vide(code)) {
            return null;
        }
        return jdbc.query("SELECT upper(dimension_physique) FROM ref_unites_mesure WHERE upper(code) = upper(?)",
                (rs, i) -> rs.getString(1), code.strip()).stream().findFirst().orElse(null);
    }

    static void obligatoire(Constats c, String champ, String valeur, String message) {
        if (vide(valeur)) {
            c.refuser(champ, "CHAMP_OBLIGATOIRE", message);
        }
    }
}
