package com.sodepa.erp.budgetaire.campagne.application.outputs;

import com.sodepa.erp.budgetaire.campagne.application.EtatActe;
import com.sodepa.erp.budgetaire.campagne.application.RoleMembre;

import java.time.Instant;
import java.util.List;

/**
 * Groupe de travail ; sans état ni membre tant que personne ne l'a préparé.
 *
 * @param monRole   rôle de l'utilisateur dans le groupe en vigueur ; nul s'il n'en est pas
 * @param aPreparer l'utilisateur peut composer le groupe
 * @param aSigner   l'utilisateur peut signer ou rendre la décision
 * @param aReunir   l'utilisateur peut convoquer et enregistrer les réunions
 */
public record GroupeTravailOutput(int annee, EtatActe etat, String motifRefus, List<MembreOutput> membres,
                                  String preparePar, Instant prepareLe, String decisionReference, String signePar,
                                  Instant signeLe, List<ReunionOutput> reunions, RoleMembre monRole,
                                  boolean aPreparer, boolean aSigner, boolean aReunir) {
}
