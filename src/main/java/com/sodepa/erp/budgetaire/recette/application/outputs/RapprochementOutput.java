package com.sodepa.erp.budgetaire.recette.application.outputs;

import java.time.LocalDate;
import java.util.List;

/** État de rapprochement d'un mois entre le budget, la Trésorerie et la Comptabilité (US-BUD-402). */
public record RapprochementOutput(int annee, int mois, String periode, Volet recettes, Volet depenses) {

    /** Les trois montants du mois, et les pièces qui expliquent leurs différences. */
    public record Volet(long budget, long tresorerie, long comptabilite, List<Ecart> ecarts) {
    }

    /**
     * Pièce présente d'un côté et pas de l'autre, ou pour un autre montant.
     *
     * @param tresorerie   nul si l'écart n'oppose pas la Trésorerie
     * @param comptabilite nul si l'écart n'oppose pas la Comptabilité
     */
    public record Ecart(TypeEcart type, String typeLibelle, String piece, String libelle, LocalDate date, Long budget,
                        Long tresorerie, Long comptabilite) {
    }

    public enum TypeEcart {
        ENCAISSEMENT_A_IMPUTER("Encaissement à imputer"),
        ENCAISSEMENT_NON_COMPTABILISE("Encaissement sans écriture"),
        PRODUIT_SANS_ENCAISSEMENT("Écriture de produit sans encaissement"),
        LIQUIDATION_ET_PAIEMENT("Liquidé et payé différents"),
        LIQUIDATION_NON_COMPTABILISEE("Liquidation sans écriture"),
        CHARGE_SANS_LIQUIDATION("Écriture de dépense sans liquidation"),
        MONTANTS_DIFFERENTS("Montants différents");

        private final String libelle;

        TypeEcart(String libelle) {
            this.libelle = libelle;
        }

        public String libelle() {
            return libelle;
        }
    }
}
