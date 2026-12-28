package com.sodepa.erp.budgetaire.projet.application;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;

/** Les quatre volets d'un avant-projet ([PB] § 4.2, étape 16) ; une activité peut porter des dépenses de toute section. */
public enum VoletBudget {
    FONCTIONNEMENT("Charges de fonctionnement"),
    PRODUITS("Produits"),
    ACTIVITES("Activités"),
    INVESTISSEMENTS("Investissements");

    private final String libelle;

    VoletBudget(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }

    /** Une nature de recette va aux produits, une dépense au volet de sa section ou à une activité. */
    public boolean accepte(NatureBudgetaireEntity nature) {
        return switch (this) {
            case FONCTIONNEMENT -> nature.getSection() == SectionBudgetaire.FONCTIONNEMENT;
            case PRODUITS -> nature.getSens() == SensBudgetaire.RECETTE;
            case ACTIVITES -> nature.getSens() == SensBudgetaire.DEPENSE;
            case INVESTISSEMENTS -> nature.getSection() == SectionBudgetaire.INVESTISSEMENT;
        };
    }

    /** Nom d'une section du budget : celui du volet qui la porte. */
    public static String libelle(SectionBudgetaire section) {
        return switch (section) {
            case FONCTIONNEMENT -> FONCTIONNEMENT.libelle;
            case PRODUITS -> PRODUITS.libelle;
            case INVESTISSEMENT -> INVESTISSEMENTS.libelle;
        };
    }

    public static VoletBudget de(NatureBudgetaireEntity nature) {
        return switch (nature.getSection()) {
            case FONCTIONNEMENT -> FONCTIONNEMENT;
            case PRODUITS -> PRODUITS;
            case INVESTISSEMENT -> INVESTISSEMENTS;
        };
    }
}
