package com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Exercices budgétaires, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class ExerciceBudgetaireReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "BUDGET_EXERCICE";

    private final ExerciceBudgetaireRepository exerciceRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return exerciceRepository.findAll(Sort.by(Sort.Direction.DESC, "annee")).stream()
                .filter(e -> filtre.isEmpty() || String.valueOf(e.getAnnee()).contains(filtre))
                .limit(Math.max(1, max))
                .map(ExerciceBudgetaireReferencesCircuit::option)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        String texte = valeur.trim();
        if (cle == ReferenceCible.Cle.CODE) {
            try {
                return exerciceRepository.findByAnnee(Integer.parseInt(texte))
                        .map(ExerciceBudgetaireReferencesCircuit::option);
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
        return uuid(texte).flatMap(exerciceRepository::findById).map(ExerciceBudgetaireReferencesCircuit::option);
    }

    private static OptionReference option(ExerciceBudgetaireEntity e) {
        String code = String.valueOf(e.getAnnee());
        return new OptionReference(e.getId().toString(), code, "Exercice " + code + " (" + e.getEtat().name() + ")");
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
