package com.sodepa.erp.budgetaire.indicateur.application.outputs;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Indicateur d'un élément et sa valeur à la fin d'un trimestre.
 *
 * @param valeur      nulle tant qu'elle n'est pas renseignée
 * @param tauxAtteinte valeur / cible, en pourcentage
 * @param modifiable  l'utilisateur peut saisir la valeur
 */
public record IndicateurSuiviOutput(UUID elementId, String elementCode, String elementLibelle,
                                    NiveauProgrammatique niveau, String indicateur, String unite, BigDecimal cible,
                                    BigDecimal valeur, BigDecimal tauxAtteinte, String commentaire, String saisieParNom,
                                    Instant saisieLe, boolean modifiable) {
}
