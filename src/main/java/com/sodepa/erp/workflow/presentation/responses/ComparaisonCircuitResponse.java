package com.sodepa.erp.workflow.presentation.responses;

import java.util.List;
import java.util.UUID;

/**
 * Ce que change une demande sur un circuit, telle que son valideur la lit :
 * le circuit en service d'un côté, ce qui est proposé de l'autre.
 *
 * @param operation         CIRCUIT_ACTIVER, CIRCUIT_DESACTIVER ou CIRCUIT_MODIFIER
 * @param circuitId         le circuit visé, pour ouvrir sa page
 * @param versionDemandee   version du circuit vue à la demande
 * @param versionActuelle   version du circuit aujourd'hui
 * @param versionChangee    vrai si le circuit a changé depuis : la demande ne peut qu'être rejetée
 * @param changements       une ligne par élément changé
 */
public record ComparaisonCircuitResponse(
        String operation,
        UUID circuitId,
        String circuitCode,
        String circuitIntitule,
        Integer versionDemandee,
        Integer versionActuelle,
        boolean versionChangee,
        List<Changement> changements) {

    /**
     * @param element  ce qui change (« Intitulé », « Étape 2 »…)
     * @param enService sa valeur dans le circuit en service ; vide s'il est ajouté
     * @param propose   sa valeur proposée ; vide s'il est retiré
     */
    public record Changement(String element, String enService, String propose) {
    }
}
