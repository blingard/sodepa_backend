package com.sodepa.erp.share.doublons;

import java.util.List;

/**
 * Ce que la demande ou la saisie garde de son contrôle : sa clé, pour être
 * reconnue par les créations suivantes, et, si l'auteur a maintenu sa création
 * malgré une ressemblance, son motif et ce qui ressemblait.
 */
public record SignalementDoublon(String cle, String motif, List<Ressemblance> ressemblances) {

    public static final SignalementDoublon AUCUN = new SignalementDoublon(null, null, List.of());

    public SignalementDoublon {
        ressemblances = ressemblances == null ? List.of() : List.copyOf(ressemblances);
    }

    /** Vrai si l'auteur a maintenu sa création malgré une ressemblance. */
    public boolean confirme() {
        return motif != null && !motif.isBlank();
    }
}
