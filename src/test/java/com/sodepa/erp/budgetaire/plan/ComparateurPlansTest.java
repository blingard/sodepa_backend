package com.sodepa.erp.budgetaire.plan;

import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.plan.application.comparaison.ComparateurPlans;
import com.sodepa.erp.budgetaire.plan.application.controle.ChampModifie;
import com.sodepa.erp.budgetaire.plan.application.controle.EcartPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ElementPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.ACTION;
import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.PROGRAMME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Comparaison de deux plans (US-BUD-106) : ce que le rapport d'analyse montre
 * et ce que la validation rejoue.
 */
class ComparateurPlansTest {

    private static final UUID DIALLO = UUID.fromString("d1a11000-0000-4000-8000-000000000001");
    private static final UUID MBARGA = UUID.fromString("d1a11000-0000-4000-8000-000000000002");

    private static ElementPlan element(String code, String libelle, UUID responsable, String login,
                                       List<IndicateurCible> indicateurs, boolean actif) {
        return new ElementPlan(code, code.contains("-") ? ACTION : PROGRAMME,
                code.contains("-") ? code.substring(0, code.indexOf('-')) : null,
                libelle, null, responsable, login, indicateurs, actif, null);
    }

    @Test
    @DisplayName("création, réactivation, modification et retrait, dans l'ordre du rapport puis par code")
    void quatreTypesDEcart() {
        List<ElementPlan> depart = List.of(
                element("P01", "Production animale", DIALLO, "a.diallo", List.of(), true),
                element("P01-A02", "Alimentation", null, null, List.of(), true),
                element("P01-A01", "Santé", null, null, List.of(), true),
                element("P02", "Pêche", MBARGA, "j.mbarga", List.of(), false),
                element("P03", "Forêt", MBARGA, "j.mbarga", List.of(), true));
        List<ElementPlan> nouveau = List.of(
                element("P01", "Production animale", MBARGA, "j.mbarga", List.of(), true),
                element("P01-A01", "Santé", null, null, List.of(), true),
                element("P01-A03", "Abreuvement", null, null, List.of(), true),
                element("P02", "Pêche", MBARGA, "j.mbarga", List.of(), true),
                element("P03", "Forêt", MBARGA, "j.mbarga", List.of(), true));

        ComparateurPlans.Resultat resultat = ComparateurPlans.comparer(depart, nouveau);

        assertEquals(List.of(TypeEcart.CREATION, TypeEcart.REACTIVATION, TypeEcart.MODIFICATION, TypeEcart.RETRAIT),
                resultat.ecarts().stream().map(EcartPlan::type).toList());
        assertEquals(List.of("P01-A03", "P02", "P01", "P01-A02"),
                resultat.ecarts().stream().map(EcartPlan::code).toList());
        assertEquals(List.of(new ChampModifie("responsable", "a.diallo", "j.mbarga")),
                resultat.ecarts().get(2).champs());
        assertEquals(2, resultat.inchanges());
    }

    @Test
    @DisplayName("un élément déjà désactivé et absent du nouveau plan n'est pas « retiré » une seconde fois")
    void desactiveAbsent() {
        List<ElementPlan> depart = List.of(element("P02", "Pêche", MBARGA, "j.mbarga", List.of(), false));

        assertEquals(List.of(), ComparateurPlans.comparer(depart, List.of()).ecarts());
    }

    @Test
    @DisplayName("indicateurs comparés en valeur et dans l'ordre ; le rapport les écrit en clair")
    void indicateurs() {
        IndicateurCible taux = new IndicateurCible("Taux de couverture", "%", new BigDecimal("95"));
        IndicateurCible tauxDecimal = new IndicateurCible("Taux de couverture", "%", new BigDecimal("95.0000"));
        IndicateurCible tetes = new IndicateurCible("Têtes vaccinées", "têtes", new BigDecimal("12000"));

        assertTrue(ComparateurPlans.memesIndicateurs(List.of(taux), List.of(tauxDecimal)));
        assertFalse(ComparateurPlans.memesIndicateurs(List.of(taux, tetes), List.of(tetes, taux)));

        ComparateurPlans.Resultat resultat = ComparateurPlans.comparer(
                List.of(element("P01", "Production", DIALLO, "a.diallo", List.of(taux), true)),
                List.of(element("P01", "Production", DIALLO, "a.diallo", List.of(taux, tetes), true)));

        assertEquals(List.of(new ChampModifie("indicateurs", "Taux de couverture : 95 %",
                        "Taux de couverture : 95 % ; Têtes vaccinées : 12000 têtes")),
                resultat.ecarts().get(0).champs());
    }
}
