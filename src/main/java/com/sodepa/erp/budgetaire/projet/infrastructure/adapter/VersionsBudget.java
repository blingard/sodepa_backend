package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.projet.application.EtatProjet;
import com.sodepa.erp.budgetaire.projet.application.outputs.VersionBudgetaireOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetBudgetEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetBudgetRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetLigneRepository;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.VersionRectifieeRepository;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;

/**
 * Toutes les versions d'un budget, lues sous la même forme : projets
 * consolidés puis arbitrés, budget de l'exercice, versions rectifiées.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VersionsBudget {

    private static final String BUDGET = "BUDGET";

    private final ProjetBudgetRepository projetRepository;
    private final ProjetLigneRepository projetLigneRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final VersionRectifieeRepository rectifieeRepository;

    public record Combinaison(UUID structureId, UUID elementId, UUID natureId) {
    }

    /** @param sourceId nulle pour une recette sans source */
    public record Montant(Combinaison combinaison, UUID sourceId, long valeur) {
    }

    /** De la plus ancienne à la plus récente. */
    List<VersionBudgetaireOutput> lister(ExerciceBudgetaireEntity exercice) {
        List<VersionBudgetaireOutput> versions = new ArrayList<>();
        projetRepository.findByExerciceIdOrderByNumeroDesc(exercice.getId()).reversed().forEach(p -> {
            versions.add(new VersionBudgetaireOutput("C" + p.getNumero(), "Projet n° " + p.getNumero()
                    + " — consolidé"));
            if (p.getEtat() != EtatProjet.CONSOLIDE) {
                versions.add(new VersionBudgetaireOutput("A" + p.getNumero(), "Projet n° " + p.getNumero()
                        + " — arbitré"));
            }
        });
        if (ligneRepository.existsByExerciceId(exercice.getId())) {
            versions.add(new VersionBudgetaireOutput(BUDGET, switch (exercice.getEtat()) {
                case EN_PREPARATION -> "Budget " + exercice.getAnnee() + " — en préparation";
                default -> "Budget " + exercice.getAnnee() + " — approuvé par le CA";
            }));
        }
        rectifieeRepository.findByExerciceIdOrderByRangDesc(exercice.getId()).reversed().forEach(r -> versions
                .add(new VersionBudgetaireOutput("R" + r.getRang(), "Budget rectifié n° " + r.getRang())));
        return versions;
    }

    VersionBudgetaireOutput trouver(ExerciceBudgetaireEntity exercice, String cle) {
        return lister(exercice).stream().filter(v -> v.cle().equals(cle)).findFirst()
                .orElseThrow(() -> new RessourceIntrouvableException("Cette version du budget n'existe pas."));
    }

    List<Montant> montants(ExerciceBudgetaireEntity exercice, String cle) {
        if (BUDGET.equals(cle)) {
            return budget(exercice, l -> l.getCreditInitial());
        }
        int rang = Integer.parseInt(cle.substring(1));
        if (cle.charAt(0) == 'R') {
            long numero = rectifieeRepository.numeroDeLaDerniereOperation(exercice.getId(), rang).orElseThrow();
            Map<UUID, Long> credits = rectifieeRepository.credits(exercice.getId(), numero, false, true, List.of(),
                    Pageable.unpaged()).stream().collect(Collectors.toMap(r -> (UUID) r[0], r -> (Long) r[7]));
            return budget(exercice, l -> credits.get(l.getId()));
        }
        UUID projetId = projetRepository.findByExerciceIdOrderByNumeroDesc(exercice.getId()).stream()
                .filter(p -> p.getNumero() == rang).findFirst().orElseThrow().getId();
        return projetLigneRepository.findByProjetId(projetId).stream().map(l -> new Montant(new Combinaison(
                l.getStructureId(), l.getElementId(), l.getNatureId()), l.getSourceId(),
                cle.charAt(0) == 'C' ? l.getPropose() : l.actuel())).toList();
    }

    /** Le budget validé en interne, corrections comprises ; à défaut, le projet arbitré. */
    List<Montant> enVigueur(ExerciceBudgetaireEntity exercice, ProjetBudgetEntity projet) {
        return montants(exercice, projet.getEtat() == EtatProjet.VALIDE_DG ? BUDGET : "A" + projet.getNumero());
    }

    private List<Montant> budget(ExerciceBudgetaireEntity exercice, ToLongFunction<LigneBudgetaireEntity> credit) {
        return ligneRepository.findByExerciceId(exercice.getId()).stream().map(l -> new Montant(new Combinaison(
                l.getStructureId(), l.getElementId(), l.getNatureId()), l.getSourceId(), credit.applyAsLong(l))).toList();
    }
}
