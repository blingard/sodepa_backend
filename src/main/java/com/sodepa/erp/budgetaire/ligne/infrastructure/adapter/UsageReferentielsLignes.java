package com.sodepa.erp.budgetaire.ligne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.UsageReferentiels;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Usage des référentiels par les lignes des budgets approuvés ou exécutoires
 * (US-BUD-109, US-BUD-103).
 *
 * <p>
 * Remplace la réponse provisoire « non utilisé » que les référentiels
 * recevaient depuis US-BUD-104. En préparation, une ligne se corrige ou se
 * supprime : rien ne bloque. Un budget approuvé par le CA est figé et attend
 * sa décision exécutoire, qui refuserait une dimension désactivée entre-temps :
 * il bloque, comme un budget exécutoire. Une fois l'exercice clos, plus rien
 * ne s'y impute.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UsageReferentielsLignes implements UsageReferentiels {

    private static final List<EtatExercice> ETATS_BLOQUANTS = List.of(EtatExercice.APPROUVE_CA, EtatExercice.EXECUTOIRE);

    private final LigneBudgetaireRepository ligneRepository;
    private final BrancheNomenclature branche;

    /** Une ligne posée sur une tâche bloque aussi l'activité, l'action et le programme au-dessus. */
    @Override
    public boolean elementUtilise(UUID elementId) {
        Set<UUID> ids = new HashSet<>(branche.descendants(elementId));
        ids.add(elementId);
        return ligneRepository.elementsCites(ids, ETATS_BLOQUANTS);
    }

    @Override
    public boolean structureUtilisee(UUID structureId) {
        return ligneRepository.structureCitee(structureId, ETATS_BLOQUANTS);
    }

    @Override
    public boolean natureUtilisee(UUID natureId) {
        return ligneRepository.natureCitee(natureId, ETATS_BLOQUANTS);
    }

    @Override
    public boolean sourceUtilisee(UUID sourceId) {
        return ligneRepository.sourceCitee(sourceId, ETATS_BLOQUANTS);
    }
}
