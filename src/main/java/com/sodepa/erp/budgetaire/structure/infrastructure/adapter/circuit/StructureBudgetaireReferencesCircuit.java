package com.sodepa.erp.budgetaire.structure.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Structures budgétaires actives, pour les champs de circuit qui en désignent une. */
@Component
@RequiredArgsConstructor
public class StructureBudgetaireReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "BUDGET_STRUCTURE";

    private final StructureBudgetaireRepository structureRepository;
    private final UniteOrganisationnelleRepository uniteRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        List<StructureBudgetaireEntity> actives = structureRepository.findAllByActifTrue();
        Map<UUID, UniteOrganisationnelleEntity> unites = uniteRepository.findAllById(
                actives.stream().map(StructureBudgetaireEntity::getUniteId).toList())
                .stream()
                .collect(Collectors.toMap(UniteOrganisationnelleEntity::getId, Function.identity()));
        return actives.stream()
                .map(s -> option(s, unites.get(s.getUniteId())))
                .filter(o -> filtre.isEmpty() || o.libelle().toLowerCase(Locale.ROOT).contains(filtre))
                .limit(Math.max(1, max))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        return uuid(valeur.trim())
                .flatMap(structureRepository::findById)
                .map(s -> option(s, uniteRepository.findById(s.getUniteId()).orElse(null)));
    }

    private static OptionReference option(StructureBudgetaireEntity s, UniteOrganisationnelleEntity u) {
        String code = u != null ? u.getCode() : s.getId().toString();
        String libelle = u != null ? u.getCode() + " — " + u.getIntitule() : s.getId().toString();
        return new OptionReference(s.getId().toString(), code, libelle);
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
