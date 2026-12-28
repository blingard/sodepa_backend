package com.sodepa.erp.budgetaire.importation.application.outputs;

import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.importation.infrastructure.entities.EtatVersionBudget;
import com.sodepa.erp.budgetaire.importation.infrastructure.entities.VersionBudgetEntity;

import java.time.Instant;
import java.util.UUID;

/** Version importée du budget d'un exercice, avec ses totaux en FCFA. */
public record VersionBudgetOutput(UUID id, UUID exerciceId, int numero, EtatVersionBudget etat, String fichierNom,
                                  String commentaire, int nbLignes, long totalFonctionnement, long totalInvestissement,
                                  long totalCharges, long totalRecettes, String soumisPar, String soumisParNom,
                                  Instant soumisLe, String validePar, String valideParNom, Instant valideLe,
                                  String motifRejet) {

    public static VersionBudgetOutput depuis(VersionBudgetEntity v, NomsActeurs noms) {
        return new VersionBudgetOutput(v.getId(), v.getExerciceId(), v.getNumero(), v.getEtat(), v.getFichierNom(),
                v.getCommentaire(), v.getNbLignes(), v.getTotalFonctionnement(), v.getTotalInvestissement(),
                v.getTotalFonctionnement() + v.getTotalInvestissement(), v.getTotalRecettes(),
                v.getSoumisPar(), noms.de(v.getSoumisPar()), v.getSoumisLe(),
                v.getValidePar(), noms.de(v.getValidePar()), v.getValideLe(), v.getMotifRejet());
    }
}
