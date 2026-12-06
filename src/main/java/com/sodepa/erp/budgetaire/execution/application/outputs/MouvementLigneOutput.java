package com.sodepa.erp.budgetaire.execution.application.outputs;

import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Un mouvement de l'historique d'une ligne (US-BUD-114).
 *
 * @param numeroOperation numéro d'ordre de l'opération dans le journal, croissant avec le temps
 * @param typeOperation   ce qu'a demandé l'appelant ; une correction écrit des mouvements de même type, de signe opposé
 * @param type            compteur touché
 * @param montant         FCFA, signé (une libération, un désengagement sont négatifs)
 * @param disponibleApres disponible de la ligne juste après ce mouvement
 * @param dateOperation   date de l'acte (visa, signature du BE, décision exécutoire)
 * @param enregistreLe    instant d'écriture dans le journal
 * @param auteurId        utilisateur de la session qui a déclenché l'opération
 * @param auteurNom       « Prénom Nom », nul si l'auteur n'est pas un utilisateur connu
 * @param pieceModule     module de la pièce d'origine (ACHATS, BUDGET…) : le front en déduit le lien
 * @param motif           motif d'une correction
 */
public record MouvementLigneOutput(UUID id, UUID operationId, long numeroOperation, TypeOperation typeOperation, TypeMouvement type,
                                   long montant, long disponibleApres, LocalDate dateOperation, Instant enregistreLe,
                                   String auteurId, String auteurNom, String pieceModule, String pieceType,
                                   String pieceReference, String motif) {
}
