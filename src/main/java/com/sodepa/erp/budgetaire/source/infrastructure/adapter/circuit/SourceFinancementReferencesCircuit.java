package com.sodepa.erp.budgetaire.source.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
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

/** Sources de financement actives, pour les champs de circuit qui en désignent une. */
@Component
@RequiredArgsConstructor
public class SourceFinancementReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "BUDGET_SOURCE_FINANCEMENT";

    private final SourceFinancementRepository sourceRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return sourceRepository.findAll(Sort.by(Sort.Direction.ASC, "code")).stream()
                .filter(SourceFinancementEntity::isActif)
                .filter(s -> filtre.isEmpty()
                        || (s.getCode() != null && s.getCode().toLowerCase(Locale.ROOT).contains(filtre))
                        || (s.getLibelle() != null && s.getLibelle().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(SourceFinancementReferencesCircuit::option)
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
            return sourceRepository.findAll().stream()
                    .filter(s -> texte.equalsIgnoreCase(s.getCode()))
                    .findFirst()
                    .map(SourceFinancementReferencesCircuit::option);
        }
        return uuid(texte).flatMap(sourceRepository::findById).map(SourceFinancementReferencesCircuit::option);
    }

    private static OptionReference option(SourceFinancementEntity s) {
        return new OptionReference(s.getId().toString(), s.getCode(), s.getCode() + " — " + s.getLibelle());
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
