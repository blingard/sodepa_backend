package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.ProgrammesCampagne;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Nomenclature, natures, sources et structures lues une fois, pour nommer et
 * regrouper les lignes d'une proposition ou d'un projet.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NomsDimensions {

    private final ProgrammesCampagne programmes;
    private final NatureBudgetaireRepository natureRepository;
    private final SourceFinancementRepository sourceRepository;
    private final StructureBudgetaireRepository structureRepository;
    private final LignesDepense lignes;

    public record Noms(ProgrammesCampagne.Nomenclature nomenclature, Map<UUID, NatureBudgetaireEntity> natures,
                       Map<UUID, SourceFinancementEntity> sources, Map<UUID, StructureBudgetaireEntity> structures,
                       Map<UUID, String> nomsStructures) {

        public ElementProgrammatiqueEntity element(UUID id) {
            return nomenclature.de(id);
        }

        public ElementProgrammatiqueEntity programme(UUID elementId) {
            return nomenclature.de(nomenclature.programmeDe(elementId));
        }

        public NatureBudgetaireEntity nature(UUID id) {
            return natures.get(id);
        }

        public boolean depense(UUID natureId) {
            return natures.get(natureId).getSens() == SensBudgetaire.DEPENSE;
        }

        public String structure(UUID id) {
            return nomsStructures.get(id);
        }

        /** « SRC-01 — Ressources propres » ; nul sans source. */
        public String source(UUID id) {
            return id == null ? null : sources.get(id).getCode() + " — " + sources.get(id).getLibelle();
        }

        /** « P01-A01-01-T01 × 6043 », comme une ligne du budget. */
        public String reference(UUID elementId, UUID natureId) {
            return element(elementId).getCode() + " × " + nature(natureId).getCode();
        }

        public String libelle(UUID elementId, UUID natureId) {
            return element(elementId).getLibelle() + " / " + nature(natureId).getLibelle();
        }
    }

    public Noms lire() {
        Map<UUID, StructureBudgetaireEntity> structures = structureRepository.findAll().stream()
                .collect(Collectors.toMap(StructureBudgetaireEntity::getId, Function.identity()));
        return new Noms(programmes.nomenclature(), natureRepository.findAll().stream()
                .collect(Collectors.toMap(NatureBudgetaireEntity::getId, Function.identity())),
                sourceRepository.findAll().stream()
                        .collect(Collectors.toMap(SourceFinancementEntity::getId, Function.identity())),
                structures, lignes.structures(structures.keySet()));
    }
}
