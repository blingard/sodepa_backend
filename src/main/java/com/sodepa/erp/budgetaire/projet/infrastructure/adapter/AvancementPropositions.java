package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.application.RetardatairesEtape;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.ProgrammesCampagne;
import com.sodepa.erp.budgetaire.projet.application.TypeProposition;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PropositionEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.PropositionRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Étapes du chronogramme que partagent les programmes (14, 15) et les unités (16) : faites quand tous ont transmis. */
@Component
@RequiredArgsConstructor
public class AvancementPropositions implements RetardatairesEtape {

    private final PropositionRepository propositionRepository;
    private final StructureBudgetaireRepository structureRepository;
    private final ProgrammesCampagne programmes;
    private final DestinatairesBudget destinataires;
    private final ChronogrammeCampagne chronogramme;

    void changee(UUID exerciceId, TypeProposition type) {
        boolean toutes = type == TypeProposition.PPA ? programmesEnRetard(exerciceId).isEmpty()
                : structuresEnRetard(exerciceId).isEmpty();
        for (EtapeCampagne e : type == TypeProposition.PPA ? List.of(EtapeCampagne.DECLINAISON_TACHES,
                EtapeCampagne.BUDGETISATION_TACHES) : List.of(EtapeCampagne.AVANT_PROJETS)) {
            if (toutes) {
                chronogramme.faite(exerciceId, e);
            } else {
                chronogramme.aRefaire(exerciceId, e);
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Set<UUID>> retardataires(UUID exerciceId, EtapeCampagne etape) {
        return switch (etape) {
            case DECLINAISON_TACHES, BUDGETISATION_TACHES -> Optional.of(programmesEnRetard(exerciceId).stream()
                    .map(ElementProgrammatiqueEntity::getResponsableId).filter(Objects::nonNull)
                    .collect(Collectors.toSet()));
            case AVANT_PROJETS -> Optional.of(structuresEnRetard(exerciceId).stream()
                    .flatMap(s -> destinataires.ordonnateur(s).stream()).collect(Collectors.toSet()));
            default -> Optional.empty();
        };
    }

    List<ElementProgrammatiqueEntity> programmesEnRetard(UUID exerciceId) {
        Set<UUID> transmises = transmises(exerciceId);
        return programmes.nomenclature().programmes().stream().filter(p -> !transmises.contains(p.getId())).toList();
    }

    List<StructureBudgetaireEntity> structuresEnRetard(UUID exerciceId) {
        Set<UUID> transmises = transmises(exerciceId);
        return structureRepository.findAll().stream().filter(StructureBudgetaireEntity::isActif)
                .filter(s -> !transmises.contains(s.getId())).toList();
    }

    private Set<UUID> transmises(UUID exerciceId) {
        return propositionRepository.findByExerciceId(exerciceId).stream().filter(p -> p.getCircuit().soumis())
                .map(PropositionEntity::objetId).collect(Collectors.toSet());
    }
}
