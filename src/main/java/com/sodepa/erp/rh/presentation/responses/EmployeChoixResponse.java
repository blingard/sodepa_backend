package com.sodepa.erp.rh.presentation.responses;

import java.util.UUID;

/**
 * Ce qu'il faut pour reconnaître un employé quand on le choisit dans un formulaire, et rien de plus :
 * ni état civil, ni coordonnées, ni salaire, ni compte bancaire.
 */
public record EmployeChoixResponse(
        UUID id,
        UUID utilisateurId,
        String matricule,
        String nomComplet,
        UUID posteId,
        String posteIntitule,
        UUID uniteId,
        String uniteIntitule) {
}
