package com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter;

import com.sodepa.erp.budgetaire.execution.application.RegimeTransitoire;
import com.sodepa.erp.budgetaire.execution.application.RegimeTransitoire.PlafondLigne;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Ce qu'une ligne peut encore dépenser tant que son budget n'est pas
 * exécutoire (#278). Ses crédits ne sont pas ouverts : son disponible est nul,
 * ou négatif dès la première dépense, alors que le moteur la contrôle sur son
 * plafond. C'est le reste de ce plafond, à la date du jour, qu'il faut lire.
 */
@Component
@RequiredArgsConstructor
public class DisponibleTransitoire {

    private final RegimeTransitoire regime;
    private final LigneBudgetaireRepository ligneRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final SituationLigneRepository situationRepository;
    private final Clock horloge;

    /**
     * Reste de chaque ligne d'un exercice en régime transitoire, zéro si sa
     * nature n'est pas autorisée ; une ligne absente se lit sur ses crédits.
     */
    @Transactional(readOnly = true)
    public Map<UUID, Long> restes(Collection<UUID> ligneIds) {
        Map<UUID, Long> restes = new HashMap<>();
        if (ligneIds.isEmpty()) {
            return restes;
        }
        Map<UUID, List<LigneBudgetaireEntity>> parExercice = ligneRepository.findAllById(ligneIds).stream()
                .collect(Collectors.groupingBy(LigneBudgetaireEntity::getExerciceId));
        for (ExerciceBudgetaireEntity e : exerciceRepository.findAllById(parExercice.keySet())) {
            if (e.getEtat() != EtatExercice.EXECUTOIRE && e.getEtat() != EtatExercice.CLOS) {
                regime.plafonds(e, parExercice.get(e.getId()), LocalDate.now(horloge))
                        .ifPresent(plafonds -> restes.putAll(restes(plafonds)));
            }
        }
        return restes;
    }

    private Map<UUID, Long> restes(Map<UUID, PlafondLigne> plafonds) {
        Map<UUID, Long> restes = new HashMap<>();
        plafonds.forEach((id, p) -> restes.put(id, p.obligatoire() ? p.montant() : 0));
        situationRepository.findAllById(plafonds.keySet()).forEach(s -> restes.computeIfPresent(s.getLigneId(),
                (id, montant) -> Math.max(0, montant - s.getMisDeCote() - s.getEngage())));
        return restes;
    }
}
