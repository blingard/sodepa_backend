package com.sodepa.erp.budgetaire.campagne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.GroupeTravailRepository;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Comptes à prévenir pour les étapes de la campagne. */
@Component
@RequiredArgsConstructor
public class DestinatairesCampagne {

    private static final String[] DPD = {"POSTE_CHEF_DPD", "POSTE_DPD_CSPP_1", "POSTE_DPD_CSPP_2"};
    private static final String[] EVALUATEURS = {"POSTE_CHEF_DCAI", "POSTE_DPD_CSPP_1", "POSTE_DPD_CSPP_2",
            "POSTE_CSCG", DestinatairesBudget.POSTE_CHEF_BUDGET};
    private static final String POSTE_SECRETARIAT_DG = "POSTE_ATTACHE_DIR";

    private final DestinatairesBudget destinataires;
    private final ElementProgrammatiqueRepository elementRepository;
    private final StructureBudgetaireRepository structureRepository;
    private final GroupeTravailRepository groupeRepository;
    private final ApplicationEventPublisher evenements;

    public Set<UUID> comptes(ActeurCampagne acteur, UUID exerciceId) {
        return switch (acteur) {
            case DPD -> destinataires.postes(DPD);
            case DIRECTION_GENERALE -> destinataires.postes(DestinatairesBudget.POSTE_DG);
            case SECRETARIAT_DG -> destinataires.postes(POSTE_SECRETARIAT_DG);
            case EVALUATEURS -> destinataires.postes(EVALUATEURS);
            case CHEFS_DE_PROGRAMME -> elementRepository.findAll().stream()
                    .filter(e -> e.getNiveau() == NiveauProgrammatique.PROGRAMME && e.isActif())
                    .map(ElementProgrammatiqueEntity::getResponsableId).filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            case UNITES -> structureRepository.findAll().stream().filter(StructureBudgetaireEntity::isActif)
                    .flatMap(s -> destinataires.ordonnateur(s).stream()).collect(Collectors.toSet());
            case GROUPE_DE_TRAVAIL -> new HashSet<>(groupeRepository.membres(exerciceId));
            case SERVICE_DU_BUDGET -> destinataires.postes(DestinatairesBudget.POSTE_CHEF_BUDGET,
                    DestinatairesBudget.POSTE_SDFBM);
        };
    }

    /** Prévient les comptes, sauf celui qui agit. */
    public void prevenir(Set<UUID> comptes, String auteur, String titre, String message) {
        Set<UUID> autres = new HashSet<>(comptes);
        autres.removeAll(DestinatairesBudget.compte(auteur));
        if (!autres.isEmpty()) {
            evenements.publishEvent(new MessageBudget(autres, titre, message));
        }
    }

    public void prevenir(ActeurCampagne acteur, UUID exerciceId, String auteur, String titre, String message) {
        prevenir(comptes(acteur, exerciceId), auteur, titre, message);
    }
}
