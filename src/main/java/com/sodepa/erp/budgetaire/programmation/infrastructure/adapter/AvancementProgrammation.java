package com.sodepa.erp.budgetaire.programmation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.application.RetardatairesEtape;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CdmtEntity;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CircuitDossier;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.PerformanceEntity;
import com.sodepa.erp.budgetaire.programmation.infrastructure.repo.CdmtRepository;
import com.sodepa.erp.budgetaire.programmation.infrastructure.repo.PerformanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Tient les étapes du chronogramme que les chefs de programme partagent : une
 * étape est faite quand tous l'ont faite, et la relance ne vise que les autres.
 */
@Component
@RequiredArgsConstructor
public class AvancementProgrammation implements RetardatairesEtape {

    private final CdmtRepository cdmtRepository;
    private final PerformanceRepository performanceRepository;
    private final ProgrammesCampagne programmes;
    private final ChronogrammeCampagne chronogramme;

    void cdmtChange(UUID exerciceId) {
        avancer(exerciceId, cdmts(exerciceId), List.of(EtapeCampagne.REVISION_CDMT),
                List.of(EtapeCampagne.CONSOLIDATION_CDMT));
    }

    void performanceChangee(UUID exerciceId) {
        avancer(exerciceId, performances(exerciceId), List.of(EtapeCampagne.PROJET_PERFORMANCE),
                List.of(EtapeCampagne.CONSOLIDATION_PPA, EtapeCampagne.VALIDATION_PPA));
    }

    private void avancer(UUID exerciceId, Map<UUID, CircuitDossier> dossiers, List<EtapeCampagne> soumission,
                         List<EtapeCampagne> validation) {
        List<UUID> attendus = programmes.nomenclature().programmes().stream().map(ElementProgrammatiqueEntity::getId)
                .toList();
        marquer(exerciceId, soumission, attendus.stream().allMatch(p -> rendu(dossiers.get(p))));
        marquer(exerciceId, validation, attendus.stream().allMatch(p -> dossiers.containsKey(p)
                && dossiers.get(p).valide()));
    }

    private void marquer(UUID exerciceId, List<EtapeCampagne> etapes, boolean faites) {
        etapes.forEach(e -> {
            if (faites) {
                chronogramme.faite(exerciceId, e);
            } else {
                chronogramme.aRefaire(exerciceId, e);
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Set<UUID>> retardataires(UUID exerciceId, EtapeCampagne etape) {
        Map<UUID, CircuitDossier> dossiers = switch (etape) {
            case REVISION_CDMT -> cdmts(exerciceId);
            case PROJET_PERFORMANCE -> performances(exerciceId);
            default -> null;
        };
        return Optional.ofNullable(dossiers).map(d -> programmes.nomenclature().programmes().stream()
                .filter(p -> !rendu(d.get(p.getId()))).map(ElementProgrammatiqueEntity::getResponsableId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
    }

    private static boolean rendu(CircuitDossier dossier) {
        return dossier != null && !dossier.brouillon();
    }

    private Map<UUID, CircuitDossier> cdmts(UUID exerciceId) {
        return cdmtRepository.findByExerciceId(exerciceId).stream()
                .collect(Collectors.toMap(CdmtEntity::getProgrammeId, CdmtEntity::getCircuit));
    }

    private Map<UUID, CircuitDossier> performances(UUID exerciceId) {
        return performanceRepository.findByExerciceId(exerciceId).stream()
                .collect(Collectors.toMap(PerformanceEntity::getProgrammeId, PerformanceEntity::getCircuit));
    }
}
