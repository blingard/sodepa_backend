package com.sodepa.erp.budgetaire.commun;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Pourcentages du budget. */
public final class Taux {

    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    private Taux() {
    }

    /** {@code part / total}, en pourcentage à deux décimales : 4,5 millions sur 120 font 3,75 % ; nul sans total. */
    public static BigDecimal precis(long part, long total) {
        return precis(BigDecimal.valueOf(part), BigDecimal.valueOf(total));
    }

    public static BigDecimal precis(BigDecimal part, BigDecimal total) {
        return part == null || total == null || total.signum() == 0 ? null
                : part.multiply(CENT).divide(total, 2, RoundingMode.HALF_UP);
    }
}
