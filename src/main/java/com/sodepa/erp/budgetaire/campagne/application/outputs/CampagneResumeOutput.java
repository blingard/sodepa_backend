package com.sodepa.erp.budgetaire.campagne.application.outputs;

import com.sodepa.erp.budgetaire.campagne.application.EtatActe;

/** @param prochaine première étape non faite ; nulle quand la campagne est terminée */
public record CampagneResumeOutput(int annee, EtatActe etat, int faites, int enRetard, EtapeCampagneOutput prochaine) {
}
