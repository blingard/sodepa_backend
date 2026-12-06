package com.sodepa.erp.budgetaire.ligne.application;

/**
 * Montants d'une ligne, en FCFA (RG-BUD-024).
 *
 * <pre>
 * Disponible = crédit ouvert − mis de côté − engagé
 * </pre>
 *
 * <p>
 * Le liquidé et le payé sont inclus dans l'engagé : ils ne s'en retranchent
 * pas une seconde fois.
 * </p>
 *
 * @param creditInitial crédit voté
 * @param creditOuvert  crédit initial ± réallocations ± autres modifications, une fois le budget exécutoire
 * @param misDeCote     crédits réservés par un visa, pas encore engagés
 * @param engage        engagements signés
 * @param liquide       part de l'engagé dont le service est fait
 * @param paye          part du liquidé payée
 * @param disponible    ce qui reste à viser ou engager
 */
public record SituationLigne(long creditInitial, long creditOuvert, long misDeCote, long engage, long liquide,
                             long paye, long disponible) {

    /** Situation dont le disponible est calculé par la formule de RG-BUD-024. */
    public static SituationLigne de(long creditInitial, long creditOuvert, long misDeCote, long engage, long liquide,
                                    long paye) {
        return new SituationLigne(creditInitial, creditOuvert, misDeCote, engage, liquide, paye,
                creditOuvert - misDeCote - engage);
    }

    /**
     * Ligne sans mouvement : rien n'est ouvert, mis de côté ni engagé. Le crédit
     * ne s'ouvre que par le mouvement d'ouverture de la décision exécutoire
     * (US-BUD-103) ; les autres montants viennent du journal (US-BUD-113).
     */
    public static SituationLigne sansMouvement(long creditInitial) {
        return de(creditInitial, 0L, 0L, 0L, 0L, 0L);
    }
}
