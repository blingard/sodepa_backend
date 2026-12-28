package com.sodepa.erp.budgetaire.depense.application;

import java.util.Set;
import java.util.UUID;

/**
 * Message à remettre dans l'ERP une fois la transaction validée : une dépense
 * finalement annulée ne prévient personne.
 *
 * @param comptes identifiants des comptes à prévenir ; vide, rien ne part
 */
public record MessageBudget(Set<UUID> comptes, String titre, String message) {
}
