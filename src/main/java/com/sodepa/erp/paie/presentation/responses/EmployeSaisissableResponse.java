package com.sodepa.erp.paie.presentation.responses;

import java.util.UUID;

/**
 * Un employé à choisir pour lui saisir une variable de paie : son identité
 * seule, sans autre donnée personnelle (ni contrat, ni salaire, ni contact).
 */
public record EmployeSaisissableResponse(UUID id, String matricule, String nom, String prenom) {
}
