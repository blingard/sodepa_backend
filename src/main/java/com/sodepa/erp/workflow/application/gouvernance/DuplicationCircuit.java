package com.sodepa.erp.workflow.application.gouvernance;

import java.util.UUID;

/**
 * Demande de copie d'un circuit en un nouveau brouillon.
 *
 * @param circuitId    circuit copié
 * @param intitule     intitulé de la copie ; absent, celui du modèle suivi de « (copie) »
 * @param motifDoublon pourquoi maintenir la copie malgré un circuit ressemblant
 */
public record DuplicationCircuit(UUID circuitId, String intitule, String motifDoublon) {

    /** Intitulé que portera la copie. */
    public String intituleDeLaCopie(String modele) {
        String titre = intitule != null && !intitule.isBlank() ? intitule.strip() : modele + " (copie)";
        return titre.length() > 150 ? titre.substring(0, 150) : titre;
    }
}
