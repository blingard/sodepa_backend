package com.sodepa.erp.budgetaire.reallocation.application;

/**
 * Ce qui est arrivé à une demande, dans l'ordre où son dossier le montre.
 *
 * <p>
 * Les actions du circuit engagent leur auteur : qui en a fait une n'en fait
 * pas une autre sur le même dossier (RG-BUD-021, RG-BUD-035). Les autres
 * enregistrent un fait ou renvoient la balle.
 * </p>
 */
public enum ActionReallocation {
    DEMANDE("Demande soumise", true),
    ANALYSE("Note technique et financière jointe", true),
    COMPLEMENT_DEMANDE("Complément demandé", false),
    COMPLEMENT_FOURNI("Complément fourni", false),
    RENVOI("Renvoyée à l'analyse", false),
    PROPOSITION("Proposée par la DAF", true),
    AVIS_COMITE("Avis du comité enregistré", true),
    RELANCE_COMITE("Comité relancé", false),
    SAISINE_TUTELLE("Tutelle saisie", false),
    REPONSE_TUTELLE("Réponse de la tutelle enregistrée", false),
    DECISION("Approuvée par le DG", true),
    REJET("Rejetée par le DG", false),
    RESOLUTION_CA("Résolution du CA enregistrée", true),
    MESURE_CONSERVATOIRE("Mesure conservatoire du DG", true),
    EXECUTION("Exécutée", true),
    EXECUTION_REFUSEE("Exécution refusée", false),
    CLASSEMENT("Classée sans suite", false),
    ABANDON("Abandonnée par le demandeur", false);

    private final String libelle;
    private final boolean duCircuit;

    ActionReallocation(String libelle, boolean duCircuit) {
        this.libelle = libelle;
        this.duCircuit = duCircuit;
    }

    public String libelle() {
        return libelle;
    }

    public boolean duCircuit() {
        return duCircuit;
    }
}
