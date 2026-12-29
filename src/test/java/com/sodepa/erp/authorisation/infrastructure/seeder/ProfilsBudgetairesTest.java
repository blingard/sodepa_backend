package com.sodepa.erp.authorisation.infrastructure.seeder;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.PermissionsDeDecision;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Profils de la procédure budgétaire")
class ProfilsBudgetairesTest {

    @Test
    @DisplayName("Une réallocation analysée par un membre du Service du Budget reste exécutable par un autre")
    void leCircuitDeReallocationNeSeBloquePasDansLeService() {
        List<String> executants = porteurs(Permissions.EXECUTER_BUDGET_REALLOCATION);

        assertThat(executants).containsExactlyInAnyOrder("PROFIL_CHEF_BUDGET", "PROFIL_AGENT_BUDGET");
        assertThat(porteurs(Permissions.ANALYSER_BUDGET_REALLOCATION)).containsAll(executants);
    }

    @Test
    @DisplayName("La clôture se demande au Service du Budget et se décide à la Direction Générale")
    void quatreYeuxSurLaCloture() {
        assertThat(porteurs(Permissions.PREPARER_BUDGET_CLOTURE)).containsExactly("PROFIL_CHEF_BUDGET");
        assertThat(porteurs(Permissions.CLORE_BUDGET_EXERCICE)).isEmpty();
        assertThat(ProfilsBudgetaires.DIRECTION_GENERALE).contains(Permissions.CLORE_BUDGET_EXERCICE)
                .doesNotContain(Permissions.PREPARER_BUDGET_CLOTURE);
    }

    /** Le circuit standard mène au DAF, puis à son supérieur : sans leur droit, aucune demande ne se décide. */
    @Test
    @DisplayName("Le DAF et le DG peuvent décider de chaque demande sur un référentiel du budget")
    void lesReferentielsDuBudgetOntUnValideur() {
        List<Permissions> decisions = Arrays.stream(MakerCheckerEntityName.values())
                .filter(e -> e.name().startsWith("BUDGET_"))
                .flatMap(e -> PermissionsDeDecision.pour(e).stream()).toList();
        assertThat(decisions).hasSizeGreaterThan(8);

        for (String code : List.of("PROFIL_DAF_VALIDATION", "PROFIL_DG")) {
            assertThat(permissionsSemees(code)).as(code).containsAll(decisions);
        }
    }

    @Test
    @DisplayName("Le CSAFC impute ses recettes, explique ses écarts et remet le rapport de son unité")
    void leCsafcRendCompte() {
        for (Permissions p : List.of(Permissions.IMPUTER_BUDGET_ENCAISSEMENT, Permissions.EXPLIQUER_BUDGET_ECART,
                Permissions.ETABLIR_BUDGET_RAPPORT)) {
            assertThat(porteurs(p)).contains("PROFIL_CSAFC");
        }
    }

    /** L'écran « Nouvelle nature » cherche le compte dans le plan comptable. */
    @Test
    @DisplayName("Qui crée une nature peut chercher son compte dans le plan comptable")
    void laSaisieDesNaturesLitLePlanComptable() {
        assertThat(porteurs(Permissions.LIST_ALL_COMPTE)).containsAll(porteurs(Permissions.INIT_CREATE_BUDGET_NATURE));
    }

    @Test
    @DisplayName("Qui vise une demande peut en libérer le crédit ; l'ordonnateur de l'unité aussi, sans viser")
    void liberationDuCredit() {
        assertThat(porteurs(Permissions.LIBERER_BUDGET_VISA)).containsAll(porteurs(Permissions.VISER_BUDGET))
                .contains("PROFIL_DUO");
        assertThat(porteurs(Permissions.VISER_BUDGET)).doesNotContain("PROFIL_DUO");
    }

    private static Set<Permissions> permissionsSemees(String profil) {
        return Ref05Ref06Ref07Seeder.profilsFonctionnelsSodepa().stream().filter(p -> p.getCode().equals(profil))
                .findFirst().orElseThrow().getPermissions();
    }

    private static List<String> porteurs(Permissions permission) {
        return ProfilsBudgetaires.profils().stream().filter(p -> p.getPermissions().contains(permission))
                .map(ProfilFonctionnelEntity::getCode).toList();
    }
}
