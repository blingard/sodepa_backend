package com.sodepa.erp.workflow.application;

import com.sodepa.erp.share.erreurs.ConflitMetierException;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Marque le moment où le moteur de workflow applique une décision.
 *
 * <p>Une demande ne se tranche qu'à la fin de son circuit : hors de ce
 * moment, toute décision est refusée, quel que soit l'écran ou la route
 * qui la tente.</p>
 *
 * <p>{@link #SYSTEME} est l'identité sous laquelle le moteur applique une
 * décision validée automatiquement, quand l'auteur est lui-même l'autorité
 * finale du circuit (le DG, par exemple). Ce n'est pas un compte : personne
 * ne peut s'y connecter, et elle n'existe que le temps de cette application.</p>
 */
public final class DecisionDuMoteur {

    /** Identité du système, valideur des étapes validées automatiquement. */
    public static final UUID SYSTEME = new UUID(0L, 1L);

    private static final ThreadLocal<Integer> PROFONDEUR = ThreadLocal.withInitial(() -> 0);

    private DecisionDuMoteur() {
    }

    /** Vrai pendant que le moteur applique une décision. */
    public static boolean enCours() {
        return PROFONDEUR.get() > 0;
    }

    /** Exécute l'action en tant que décision du moteur. */
    public static <T> T pendant(Supplier<T> action) {
        PROFONDEUR.set(PROFONDEUR.get() + 1);
        try {
            return action.get();
        } finally {
            int reste = PROFONDEUR.get() - 1;
            if (reste == 0) {
                PROFONDEUR.remove();
            } else {
                PROFONDEUR.set(reste);
            }
        }
    }

    public static void pendant(Runnable action) {
        pendant(() -> {
            action.run();
            return null;
        });
    }

    /** Refuse une décision prise hors du moteur. */
    public static void exiger() {
        if (!enCours()) {
            throw new ConflitMetierException("DECISION_PAR_CIRCUIT",
                    "Cette demande se décide depuis la boîte de réception, à l'étape de son circuit.");
        }
    }
}
