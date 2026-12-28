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

    private static List<String> porteurs(Permissions permission) {
        return ProfilsBudgetaires.profils().stream().filter(p -> p.getPermissions().contains(permission))
                .map(ProfilFonctionnelEntity::getCode).toList();
    }
}
