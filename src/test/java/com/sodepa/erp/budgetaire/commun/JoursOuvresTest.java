package com.sodepa.erp.budgetaire.commun;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Délais en jours ouvrés")
class JoursOuvresTest {

    @ParameterizedTest(name = "{1} jour(s) ouvré(s) après le {0} : {2}")
    @CsvSource({
            "2026-11-30, 5, 2026-12-07",
            "2026-12-04, 1, 2026-12-07",
            "2026-12-05, 1, 2026-12-07",
            "2026-12-06, 5, 2026-12-11",
            "2026-11-30, 0, 2026-11-30",
    })
    void apres(LocalDate depuis, int jours, LocalDate attendu) {
        assertEquals(attendu, JoursOuvres.apres(depuis, jours));
    }
}
