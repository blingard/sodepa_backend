package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

import java.util.List;
import java.util.Optional;

/** Ordre des signatures après la transmission par le service (H-12, H-14). */
public enum CircuitSignature {
    /** SB, puis SDFBM, DAF et DG. */
    DIRECTION_GENERALE(List.of(EtapeSignature.SDFBM, EtapeSignature.DAF, EtapeSignature.DG)),
    /** CSAFC, puis le directeur de l'unité. */
    UNITE(List.of(EtapeSignature.DUO)),
    /** Régularisation de la paie : le DG a déjà signé les états, il signe le bon avec les titres de paiement. */
    SIGNATURE_DG(List.of(EtapeSignature.DG));

    private final List<EtapeSignature> etapes;

    CircuitSignature(List<EtapeSignature> etapes) {
        this.etapes = etapes;
    }

    public List<EtapeSignature> etapes() {
        return etapes;
    }

    /** Étape qui suit ; vide si celle-ci était la dernière. */
    public Optional<EtapeSignature> apres(EtapeSignature etape) {
        int rang = etapes.indexOf(etape) + 1;
        return rang < etapes.size() ? Optional.of(etapes.get(rang)) : Optional.empty();
    }
}
