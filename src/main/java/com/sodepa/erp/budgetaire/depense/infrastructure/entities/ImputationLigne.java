package com.sodepa.erp.budgetaire.depense.infrastructure.entities;

import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Part d'une dépense portée par une ligne budgétaire, en FCFA. */
@Embeddable
public record ImputationLigne(@Column(name = "ligne_id", nullable = false) UUID ligneId,
                              @Column(nullable = false) long montant) {

    public static List<Imputation> pourLeJournal(Collection<ImputationLigne> imputations) {
        return imputations.stream().map(i -> new Imputation(i.ligneId(), i.montant())).toList();
    }

    public static long total(Collection<ImputationLigne> imputations) {
        return imputations.stream().mapToLong(ImputationLigne::montant).sum();
    }

    /** Répartit un montant sur ce qui reste, dans l'ordre des lignes du bon. */
    public static List<ImputationLigne> repartir(long montant, List<ImputationLigne> ordre, Map<UUID, Long> restes) {
        List<ImputationLigne> parts = new ArrayList<>();
        long aRepartir = montant;
        for (ImputationLigne ligne : ordre) {
            long pris = Math.min(aRepartir, restes.getOrDefault(ligne.ligneId(), 0L));
            if (pris > 0) {
                parts.add(new ImputationLigne(ligne.ligneId(), pris));
                aRepartir -= pris;
            }
        }
        return parts;
    }
}
