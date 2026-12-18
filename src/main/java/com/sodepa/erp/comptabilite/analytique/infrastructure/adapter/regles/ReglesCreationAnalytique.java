package com.sodepa.erp.comptabilite.analytique.infrastructure.adapter.regles;

import com.sodepa.erp.comptabilite.analytique.application.usecase.AnalytiqueUseCase;
import com.sodepa.erp.comptabilite.analytique.application.usecase.CleRepartitionUseCase;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.UUID;

import static com.sodepa.erp.share.doublons.RegleSimple.vide;
import static com.sodepa.erp.share.doublons.RequetesDoublon.colonnes;
import static com.sodepa.erp.share.doublons.RequetesDoublon.parCle;

/**
 * Créations de la comptabilité analytique, sous circuit : axe, section, clé de
 * répartition. Leurs codes ({@code AA-}, {@code SA-}, {@code CR-AAAA-NNNN})
 * sont attribués à la création réelle ; un même intitulé (dans le même axe,
 * pour une section) est un doublon probable : aucune contrainte d'unicité ne
 * le couvre.
 */
@Configuration
public class ReglesCreationAnalytique {

    public static final String AXE = "AXE_ANALYTIQUE";
    public static final String SECTION = "SECTION_ANALYTIQUE";
    public static final String CLE = "CLE_REPARTITION";

    private final JdbcTemplate jdbc;

    public ReglesCreationAnalytique(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Bean
    public RegleSimple<AnalytiqueUseCase.AxeRequest> regleCreationAxeAnalytique() {
        return new RegleSimple<>(AXE, AnalytiqueUseCase.AxeRequest.class,
                (f, c) -> {
                    if (vide(f.getIntitule())) {
                        c.refuser("intitule", "CHAMP_OBLIGATOIRE", "L'intitulé de l'axe est obligatoire.");
                    }
                },
                f -> vide(f.getIntitule()) ? null
                        : CleDoublon.probable("intitule", "intitulé d'axe", CleMetier.de(f.getIntitule())),
                parCle(jdbc, "axes_analytiques", "code || ' — ' || intitule", colonnes("intitule")));
    }

    @Bean
    public RegleSimple<AnalytiqueUseCase.SectionRequest> regleCreationSectionAnalytique() {
        return new RegleSimple<>(SECTION, AnalytiqueUseCase.SectionRequest.class,
                (f, c) -> {
                    if (vide(f.getIntitule())) {
                        c.refuser("intitule", "CHAMP_OBLIGATOIRE", "L'intitulé de la section est obligatoire.");
                    }
                    if (f.getAxeId() == null || !existe("axes_analytiques", f.getAxeId())) {
                        c.refuser("axeId", "AXE_INTROUVABLE", "L'axe analytique parent n'existe pas.");
                    }
                },
                f -> vide(f.getIntitule()) ? null
                        : CleDoublon.probable("intitule", "intitulé de section dans le même axe",
                        CleMetier.de(f.getAxeId(), f.getIntitule())),
                parCle(jdbc, "sections_analytiques", "code || ' — ' || intitule",
                        colonnes("CAST(axe_id AS varchar)", "intitule")));
    }

    @Bean
    public RegleSimple<CleRepartitionUseCase.CleRequest> regleCreationCleRepartition() {
        return new RegleSimple<>(CLE, CleRepartitionUseCase.CleRequest.class,
                (f, c) -> {
                    if (vide(f.getIntitule())) {
                        c.refuser("intitule", "CHAMP_OBLIGATOIRE", "L'intitulé de la clé est obligatoire.");
                    }
                    if (f.getDetails() == null || f.getDetails().isEmpty()) {
                        c.refuser("details", "CHAMP_OBLIGATOIRE", "La clé doit répartir sur au moins une section.");
                        return;
                    }
                    BigDecimal total = BigDecimal.ZERO;
                    for (CleRepartitionUseCase.DetailRequest d : f.getDetails()) {
                        total = total.add(d.getPourcentage() != null ? d.getPourcentage() : BigDecimal.ZERO);
                        if (d.getSectionId() == null || !existe("sections_analytiques", d.getSectionId())) {
                            c.refuser("details", "SECTION_INTROUVABLE", "Une section analytique de la clé n'existe pas.");
                        }
                    }
                    if (total.compareTo(BigDecimal.valueOf(100)) != 0) {
                        c.refuser("details", "TOTAL_INVALIDE",
                                "Le total des pourcentages doit faire exactement 100 % (actuel : " + total + " %).");
                    }
                },
                f -> vide(f.getIntitule()) ? null
                        : CleDoublon.probable("intitule", "intitulé de clé de répartition", CleMetier.de(f.getIntitule())),
                parCle(jdbc, "cles_repartition", "code || ' — ' || intitule", colonnes("intitule")));
    }

    private boolean existe(String table, UUID id) {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE id = ?", Integer.class, id);
        return n != null && n > 0;
    }
}
