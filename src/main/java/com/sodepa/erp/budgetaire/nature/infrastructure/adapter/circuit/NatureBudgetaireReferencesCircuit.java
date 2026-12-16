package com.sodepa.erp.budgetaire.nature.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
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

/** Natures budgétaires actives, pour les champs de circuit qui en désignent une. */
@Component
@RequiredArgsConstructor
public class NatureBudgetaireReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "BUDGET_NATURE";

    private final NatureBudgetaireRepository natureRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return natureRepository.findAll(Sort.by(Sort.Direction.ASC, "code")).stream()
                .filter(NatureBudgetaireEntity::isActif)
                .filter(n -> filtre.isEmpty()
                        || (n.getCode() != null && n.getCode().toLowerCase(Locale.ROOT).contains(filtre))
                        || (n.getLibelle() != null && n.getLibelle().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(NatureBudgetaireReferencesCircuit::option)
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
            return natureRepository.findAll().stream()
                    .filter(n -> texte.equalsIgnoreCase(n.getCode()))
                    .findFirst()
                    .map(NatureBudgetaireReferencesCircuit::option);
        }
        return uuid(texte).flatMap(natureRepository::findById).map(NatureBudgetaireReferencesCircuit::option);
    }

    private static OptionReference option(NatureBudgetaireEntity n) {
        return new OptionReference(n.getId().toString(), n.getCode(), n.getCode() + " — " + n.getLibelle());
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
