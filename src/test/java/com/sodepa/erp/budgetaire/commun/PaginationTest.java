package com.sodepa.erp.budgetaire.commun;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Pagination des listes du budget")
class PaginationTest {

    @Test
    @DisplayName("Cent lignes au plus, et un numéro de page extravagant garde un rang que la base accepte (#278)")
    void bornes() {
        Pageable normale = CircuitReferentielBudgetaire.page(PageRequest.of(3, 20), Sort.unsorted());
        assertThat(normale.getPageNumber()).isEqualTo(3);
        assertThat(normale.getPageSize()).isEqualTo(20);

        Pageable extravagante = CircuitReferentielBudgetaire.page(PageRequest.of(Integer.MAX_VALUE, 100_000), Sort.unsorted());
        assertThat(extravagante.getPageSize()).isEqualTo(100);
        assertThat(extravagante.getOffset()).isPositive().isLessThanOrEqualTo(Integer.MAX_VALUE);
    }
}
