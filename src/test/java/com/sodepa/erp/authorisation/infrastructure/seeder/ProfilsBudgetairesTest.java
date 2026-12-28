package com.sodepa.erp.authorisation.infrastructure.seeder;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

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

    @Test
    @DisplayName("Le CSAFC impute ses recettes, explique ses écarts et remet le rapport de son unité")
    void leCsafcRendCompte() {
        for (Permissions p : List.of(Permissions.IMPUTER_BUDGET_ENCAISSEMENT, Permissions.EXPLIQUER_BUDGET_ECART,
                Permissions.ETABLIR_BUDGET_RAPPORT)) {
            assertThat(porteurs(p)).contains("PROFIL_CSAFC");
        }
    }

    private static List<String> porteurs(Permissions permission) {
        return ProfilsBudgetaires.profils().stream().filter(p -> p.getPermissions().contains(permission))
                .map(ProfilFonctionnelEntity::getCode).toList();
    }
}
