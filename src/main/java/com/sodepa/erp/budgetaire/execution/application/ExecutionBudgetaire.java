package com.sodepa.erp.budgetaire.execution.application;

import com.sodepa.erp.budgetaire.execution.application.inputs.CorrectionInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.DesengagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiberationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiquidationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PaiementInput;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;

import java.util.UUID;

/**
 * Contrat d'opérations du budget avec les autres modules (F-BUD-035, US-BUD-113).
 *
 * <p>
 * Seul point d'écriture du journal des mouvements : aucun autre module ne
 * calcule de disponible. Chaque opération est contrôlée et appliquée sous le
 * verrou des lignes qu'elle touche, prises dans un ordre fixe : deux opérations
 * simultanées ne dépassent jamais le crédit (RNF-01), et un BE sur plusieurs
 * lignes ne bloque pas un autre BE qui les prend dans un autre ordre.
 * </p>
 *
 * <p>
 * Chaque appel porte une clé d'idempotence : la même clé rejouée rend le
 * résultat initial sans nouveau mouvement (RG-BUD-031) ; réutilisée pour une
 * autre opération, elle est refusée. Les opérations des autres modules
 * s'exécutent dans leur propre transaction : un refus ne fait pas échouer
 * l'appelant, et un appelant qui échoue ensuite rejoue avec la même clé, ou
 * libère. L'ouverture, appelée par la décision exécutoire, rejoint au contraire
 * la transaction de l'exercice : toutes les lignes s'ouvrent avec lui, ou
 * aucune.
 * </p>
 *
 * <p>
 * Aucune habilitation budgétaire n'est exigée : l'appelant a déjà contrôlé
 * celle de son opération. L'auteur est l'utilisateur de la session (CT-BUD-13).
 * Seul un exercice exécutoire accepte des opérations (RG-BUD-038), hors régime
 * transitoire (US-BUD-223) et recettes.
 * </p>
 *
 * <p>
 * Une erreur de l'appelant (clé absente, montant négatif, ligne inconnue, clé
 * réutilisée) lève une exception : 400 ou 409. Un refus métier (crédit
 * insuffisant, budget non exécutoire, visa déjà consommé) est un
 * {@link ResultatOperation} refusé.
 * </p>
 */
public interface ExecutionBudgetaire {

    /** Ouvre les crédits des lignes : crédit ouvert + (US-BUD-103). */
    ResultatOperation ouvrir(OperationInput operation);

    /** Visa budgétaire : mis de côté +, refusé si le disponible ne suffit pas (RG-BUD-023). */
    ResultatOperation mettreDeCote(OperationInput operation);

    /** Visa abandonné : tout son reliquat revient au disponible. */
    ResultatOperation liberer(LiberationInput operation);

    /** BE signé : libère le reliquat de son visa, puis engagé + (RG-BUD-029). */
    ResultatOperation engager(EngagementInput operation);

    /** Annulation de tout ou partie d'un engagement : engagé −, sans toucher à ce qui est liquidé. */
    ResultatOperation desengager(DesengagementInput operation);

    /**
     * Service fait : liquidé +, au plus ce qui reste engagé et non liquidé
     * (RG-BUD-025). Définitive, elle rend aussi le reliquat au disponible.
     */
    ResultatOperation liquider(LiquidationInput operation);

    /** Paiement fait par la Trésorerie : payé +, au plus ce qui est liquidé et pas encore payé (US-BUD-216). */
    ResultatOperation constaterPaiement(PaiementInput operation);

    /** Encaissement : réalisé + sur une ligne de produits ; jamais bloqué faute de prévision (RG-BUD-026). */
    ResultatOperation imputerRecette(OperationInput operation);

    /** Mouvements inverses d'une opération erronée ; une opération ne se corrige qu'une fois. */
    ResultatOperation corriger(CorrectionInput correction);

    /** Montants d'une ligne, sans effet (« consulter le disponible »). */
    SituationLigne situation(UUID ligneId);
}
