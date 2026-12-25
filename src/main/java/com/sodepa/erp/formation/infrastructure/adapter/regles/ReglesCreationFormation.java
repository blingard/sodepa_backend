package com.sodepa.erp.formation.infrastructure.adapter.regles;

import com.sodepa.erp.formation.presentation.requests.CreerPlanFormationRequest;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static com.sodepa.erp.share.doublons.RegleSimple.vide;
import static com.sodepa.erp.share.doublons.RequetesDoublon.colonnes;
import static com.sodepa.erp.share.doublons.RequetesDoublon.parCle;

/**
 * Création d'un plan annuel de formation, sous circuit. Un seul plan par
 * exercice : l'année est unique en base, doublon certain. Les visas SDRH,
 * DAF et DG suivent, comme avant, sur le plan créé.
 */
@Configuration
public class ReglesCreationFormation {

    public static final String PLAN = "PLAN_FORMATION";

    private final JdbcTemplate jdbc;

    public ReglesCreationFormation(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Bean
    public RegleSimple<CreerPlanFormationRequest> regleCreationPlanFormation() {
        return new RegleSimple<>(PLAN, CreerPlanFormationRequest.class,
                (f, c) -> {
                    if (f.getAnneeExercice() == null) {
                        c.refuser("anneeExercice", "CHAMP_OBLIGATOIRE", "L'année d'exercice est obligatoire.");
                    }
                    if (vide(f.getIntitule())) {
                        c.refuser("intitule", "CHAMP_OBLIGATOIRE", "L'intitulé du plan est obligatoire.");
                    }
                    if (f.getBudgetTotalPrevu() != null && f.getBudgetTotalPrevu().compareTo(BigDecimal.ZERO) < 0) {
                        c.refuser("budgetTotalPrevu", "VALEUR_INVALIDE", "Le budget prévu ne peut pas être négatif.");
                    }
                },
                f -> f.getAnneeExercice() == null ? null
                        : CleDoublon.certaine("anneeExercice", "exercice du plan", CleMetier.de(f.getAnneeExercice().toString())),
                parCle(jdbc, "rh_formation_plans", "annee_exercice || ' — ' || intitule",
                        colonnes("CAST(annee_exercice AS varchar)")));
    }
}
