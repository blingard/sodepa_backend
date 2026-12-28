package com.sodepa.erp.budgetaire.reallocation.application;

/** Ce que le Directeur Général peut décider sur la note de la DAF ([PB] III 3 c, étape 4). */
public enum DecisionDg {
    APPROUVER,
    /** Approuver en renvoyant au CA une demande que la table laisse au DG : elle passe au niveau 3. */
    SOUMETTRE_AU_CA,
    DEMANDER_COMPLEMENT,
    REJETER
}
