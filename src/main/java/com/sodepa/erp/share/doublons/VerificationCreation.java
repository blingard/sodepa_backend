package com.sodepa.erp.share.doublons;

import java.util.List;

/**
 * Réponse de la vérification d'une création, sans rien écrire : les refus et
 * les doublons probables, champ par champ.
 */
public record VerificationCreation(List<Constat> constats) {

    public VerificationCreation {
        constats = constats == null ? List.of() : List.copyOf(constats);
    }

    /** Vrai si un constat empêche la création. */
    public boolean refusee() {
        return constats.stream().anyMatch(Constat::bloquant);
    }

    /** Vrai si un doublon probable demande une confirmation avec motif. */
    public boolean doublonProbable() {
        return constats.stream().anyMatch(c -> !c.bloquant() && c.estUnDoublon());
    }

    public List<Ressemblance> ressemblances() {
        return constats.stream().flatMap(c -> c.ressemblances().stream()).toList();
    }
}
