package com.sodepa.erp.budgetaire.commun;

import java.time.DayOfWeek;
import java.time.LocalDate;

/** Délais comptés en jours ouvrés, du lundi au vendredi : l'ERP ne tient pas de calendrier des jours fériés. */
public final class JoursOuvres {

    private JoursOuvres() {
    }

    /** Dernier jour d'un délai de {@code jours} jours ouvrés, le premier étant le lendemain de {@code depuis}. */
    public static LocalDate apres(LocalDate depuis, int jours) {
        LocalDate date = depuis;
        for (int restants = jours; restants > 0; ) {
            date = date.plusDays(1);
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY) {
                restants--;
            }
        }
        return date;
    }
}
