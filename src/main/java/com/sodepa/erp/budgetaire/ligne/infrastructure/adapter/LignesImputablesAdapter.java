package com.sodepa.erp.budgetaire.ligne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.share.doublons.CleMetier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Lignes imputables : celles des exercices non clos. Un exercice clos ne
 * reçoit plus d'imputation ; un exercice en préparation ou approuvé est
 * accepté, car un besoin s'exprime souvent avant que le budget ne soit rendu
 * exécutoire, et le visa budgétaire vérifie ensuite le crédit disponible.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LignesImputablesAdapter implements LignesImputables {

    static final List<String> ETATS_IMPUTABLES = List.of(EtatExercice.EN_PREPARATION.name(),
            EtatExercice.APPROUVE_CA.name(), EtatExercice.EXECUTOIRE.name());

    static final List<String> TOUS_ETATS = java.util.Arrays.stream(EtatExercice.values()).map(Enum::name).toList();

    private final LigneBudgetaireRepository repository;

    @Override
    public boolean existe(String reference) {
        String normalisee = CleMetier.normaliser(reference);
        String compacte = compacter(reference);
        if (compacte.isEmpty()) {
            return false;
        }
        return repository.referenceImputable(normalisee, compacte, ETATS_IMPUTABLES);
    }

    @Override
    public long compter(String reference) {
        String compacte = compacter(reference);
        if (compacte.isEmpty()) {
            return 0;
        }
        return repository.compterReferenceImputable(CleMetier.normaliser(reference), compacte, ETATS_IMPUTABLES);
    }

    @Override
    public java.util.Optional<LigneImputable> imputable(java.util.UUID id) {
        if (id == null) {
            return java.util.Optional.empty();
        }
        return repository.ligneImputable(id.toString(), ETATS_IMPUTABLES).stream().findFirst().map(LignesImputablesAdapter::ligne);
    }

    @Override
    public java.util.Optional<LigneImputable> ligne(java.util.UUID id) {
        if (id == null) {
            return java.util.Optional.empty();
        }
        return repository.ligneImputable(id.toString(), TOUS_ETATS).stream().findFirst().map(LignesImputablesAdapter::ligne);
    }

    private static LigneImputable ligne(Object[] l) {
        return new LigneImputable(java.util.UUID.fromString((String) l[0]), (String) l[1], (String) l[2],
                ((Number) l[3]).intValue());
    }

    @Override
    public java.util.List<LigneImputable> rechercher(String recherche) {
        String normalisee = CleMetier.normaliser(recherche);
        String compacte = compacter(recherche);
        return repository.lignesImputables(compacte, normalisee.isEmpty() ? compacte : normalisee, ETATS_IMPUTABLES, LIMITE)
                .stream()
                .map(LignesImputablesAdapter::ligne)
                .toList();
    }

    /** Référence normalisée comme {@link CleMetier}, réduite à ses lettres et chiffres (comme en SQL). */
    public static String compacter(String reference) {
        return CleMetier.normaliser(reference).replaceAll("[^a-z0-9]", "");
    }
}
