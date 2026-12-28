package com.sodepa.erp.budgetaire.rapport.application;

import com.sodepa.erp.budgetaire.commun.Taux;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartOutput;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour.Periode;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.Compteur;
import com.sodepa.erp.budgetaire.indicateur.application.outputs.IndicateurSuiviOutput;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.EtatRapport;
import com.sodepa.erp.budgetaire.recette.application.outputs.FicheRecettesOutput.MontantsRecettes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Contenu d'un rapport, le même à l'écran, dans les exports et dans la copie
 * figée à la remise.
 *
 * @param structures    une rangée par structure ; vide pour le rapport d'une seule
 * @param reallocations exécutées dans la période ; rapport de la SODEPA
 * @param alertes       alertes de consommation parties dans la période ; rapport de la SODEPA
 * @param elements      programmes, actions et activités avec leurs indicateurs ; rapport trimestriel
 */
public record ContenuRapport(ExecutionDepenses depenses, NombresExecution nombres, MontantsRecettes recettes,
                             List<LigneRapport> lignes, List<EcartOutput> ecarts, int ecartsSansExplication,
                             List<StructureRapport> structures, List<ReallocationRapport> reallocations,
                             List<AlerteRapport> alertes, List<ElementRapport> elements) {

    /**
     * Dépenses de la période et cumul depuis l'ouverture de l'exercice.
     *
     * @param tauxEngagement engagé / crédit, en pourcentage ; nul sans crédit
     * @param tauxExecution  liquidé / crédit
     */
    public record ExecutionDepenses(long credit, long engagePeriode, long engage, long liquidePeriode, long liquide,
                                    long payePeriode, long paye, long disponible, BigDecimal tauxEngagement,
                                    BigDecimal tauxExecution) {

        public static ExecutionDepenses de(Collection<Periode> periodes) {
            long credit = solde(periodes, Compteur.CREDIT_OUVERT);
            long engage = solde(periodes, Compteur.ENGAGE);
            long liquide = solde(periodes, Compteur.LIQUIDE);
            return new ExecutionDepenses(credit, variation(periodes, Compteur.ENGAGE), engage,
                    variation(periodes, Compteur.LIQUIDE), liquide, variation(periodes, Compteur.PAYE),
                    solde(periodes, Compteur.PAYE), credit - solde(periodes, Compteur.MIS_DE_COTE) - engage,
                    Taux.precis(engage, credit), Taux.precis(liquide, credit));
        }

        private static long solde(Collection<Periode> periodes, Compteur compteur) {
            return periodes.stream().mapToLong(p -> p.solde(compteur)).sum();
        }

        private static long variation(Collection<Periode> periodes, Compteur compteur) {
            return periodes.stream().mapToLong(p -> p.variation(compteur)).sum();
        }
    }

    /** Niveau d'exécution en nombre de pièces. */
    public record NombresExecution(long engagementsPeriode, long engagements, long liquidationsPeriode,
                                   long liquidations, long paiementsPeriode, long paiements) {

        public static final NombresExecution AUCUN = new NombresExecution(0, 0, 0, 0, 0, 0);

        public NombresExecution plus(NombresExecution a) {
            return new NombresExecution(engagementsPeriode + a.engagementsPeriode, engagements + a.engagements,
                    liquidationsPeriode + a.liquidationsPeriode, liquidations + a.liquidations,
                    paiementsPeriode + a.paiementsPeriode, paiements + a.paiements);
        }
    }

    /** Une ligne ; ses recettes sont nulles pour une dépense, et l'inverse. */
    public record LigneRapport(UUID ligneId, String reference, String libelle, String structure, SensBudgetaire sens,
                               ExecutionDepenses depenses, MontantsRecettes recettes) {
    }

    /** @param etatRapport état du rapport de la structure ; nul s'il n'a pas été généré */
    public record StructureRapport(UUID structureId, String structure, ExecutionDepenses depenses,
                                   NombresExecution nombres, MontantsRecettes recettes, int ecarts,
                                   int ecartsSansExplication, EtatRapport etatRapport) {
    }

    public record ReallocationRapport(UUID id, String numero, String objet, String source, String cible, long montant,
                                      Instant executeeLe) {
    }

    public record AlerteRapport(String reference, String libelle, String structure, int seuil, int taux,
                                Instant signaleeLe) {
    }

    /** @param depenses exécution de tout ce que l'élément porte, sous-éléments compris */
    public record ElementRapport(UUID elementId, String code, String libelle, NiveauProgrammatique niveau,
                                 ExecutionDepenses depenses, List<IndicateurSuiviOutput> indicateurs) {
    }
}
