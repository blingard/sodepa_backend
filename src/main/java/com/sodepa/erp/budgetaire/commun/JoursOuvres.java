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

    /** Jours ouvrés après {@code debut}, {@code fin} comprise : l'inverse de {@link #apres}. */
    public static int entre(LocalDate debut, LocalDate fin) {
        int jours = 0;
        for (LocalDate date = debut.plusDays(1); !date.isAfter(fin); date = date.plusDays(1)) {
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY) {
                jours++;
            }
        }
        return jours;
    }
}
