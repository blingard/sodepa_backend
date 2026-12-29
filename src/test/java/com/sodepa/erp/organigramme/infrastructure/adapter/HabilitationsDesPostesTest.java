package com.sodepa.erp.organigramme.infrastructure.adapter;

import com.sodepa.erp.utils.DomainePermission;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Peuplement — habilitations portées par les postes")
class HabilitationsDesPostesTest {

    @Test
    @DisplayName("Aucune habilitation du budget : son profil les donne, sinon il viserait à la place de la SDFBM")
    void budgetParLeProfil() {
        assertThat(SodepaScrapedDataSeeder.habilitationsDuDg())
                .noneMatch(p -> p.domaine() == DomainePermission.BUDGET)
                .contains(Permissions.WORKFLOW_DECISION, Permissions.GET_ORGANIGRAMME_INFO);
    }

    @ParameterizedTest
    @EnumSource(value = Permissions.class, names = {"CREATE_EXPRESSION", "UPDATE_EXPRESSION", "CREATE_FOLDER",
            "ENGAGE_BUDGET", "CREATE_DEPENSE_REGIE"})
    @DisplayName("Un poste qui saisit une imputation choisit sa ligne budgétaire dans la liste")
    void choixDeLaLigne(Permissions saisie) {
        assertThat(SodepaScrapedDataSeeder.avecChoixDeLaLigne(Set.of(saisie)))
                .containsExactlyInAnyOrder(saisie, Permissions.LISTER_LIGNES_IMPUTABLES);
        assertThat(SodepaScrapedDataSeeder.avecChoixDeLaLigne(Set.of(Permissions.VIEW_EXPRESSION)))
                .containsExactly(Permissions.VIEW_EXPRESSION);
    }
}
