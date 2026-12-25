package com.sodepa.erp.share.doublons;

import java.util.List;

/**
 * Ce que le contrôle d'une création a relevé sur un champ.
 *
 * @param champ         champ du formulaire concerné ; vide pour l'ensemble
 * @param code          code stable, non traduit (ex. {@code REFERENCE_INTROUVABLE}, {@code DOUBLON_PROBABLE})
 * @param message       message en français pour l'utilisateur
 * @param bloquant      vrai : la création ne peut pas aboutir ; faux : doublon probable, à confirmer avec un motif
 * @param ressemblances fiches ou demandes ressemblantes, pour un doublon
 */
public record Constat(String champ, String code, String message, boolean bloquant, List<Ressemblance> ressemblances) {

    public static final String DOUBLON_PROBABLE = "DOUBLON_PROBABLE";
    public static final String DOUBLON_CERTAIN = "DOUBLON_CERTAIN";

    public Constat {
        ressemblances = ressemblances == null ? List.of() : List.copyOf(ressemblances);
    }

    public static Constat refus(String champ, String code, String message) {
        return new Constat(champ, code, message, true, List.of());
    }

    public boolean estUnDoublon() {
        return DOUBLON_PROBABLE.equals(code) || DOUBLON_CERTAIN.equals(code);
    }
}
