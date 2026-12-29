package com.sodepa.erp.organigramme.infrastructure.adapter;

import com.sodepa.erp.utils.DomainePermission;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Peuplement — habilitations portées par le poste du DG")
class HabilitationsDuDgTest {

    @Test
    @DisplayName("Aucune habilitation du budget : son profil les donne, sinon il viserait à la place de la SDFBM")
    void budgetParLeProfil() {
        assertThat(SodepaScrapedDataSeeder.habilitationsDuDg())
                .noneMatch(p -> p.domaine() == DomainePermission.BUDGET)
                .contains(Permissions.WORKFLOW_DECISION, Permissions.GET_ORGANIGRAMME_INFO);
    }
}
