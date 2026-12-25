package com.sodepa.erp.workflow.application.gouvernance;

import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleSimple;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowDefinitionRepository;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Optional;

/**
 * Création d'un circuit de validation, qu'il naisse d'une saisie ou d'une
 * copie. Refusé s'il ne pourrait pas être enregistré (étapes, valideurs,
 * lanceurs, cible) ; un circuit courant de même cible (type d'entité ou
 * opération) et de même intitulé est un doublon probable : aucune contrainte
 * d'unicité ne couvre l'intitulé. Le code ({@code WFD-…}) est attribué à
 * l'enregistrement.
 */
@Configuration
public class ReglesCreationCircuit {

    public static final String TYPE = "CIRCUIT";

    private static final String LIBELLE = "intitulé d'un circuit de même cible";

    @Bean
    public RegleSimple<CreerWorkflowDefinitionRequest> regleCreationCircuit(ObjectProvider<WorkflowService> workflows,
                                                                    WorkflowDefinitionRepository circuits) {
        return new RegleSimple<>(TYPE, CreerWorkflowDefinitionRequest.class,
                (f, constats) -> controler(constats, () -> workflows.getObject().verifierCreationDefinition(f)),
                f -> RegleSimple.vide(f.getIntitule()) ? null
                        : CleDoublon.probable("intitule", LIBELLE, cle(f.getEntite(), f.getOperation(), f.getIntitule())),
                circuits::memeCircuit);
    }

    @Bean
    public RegleSimple<DuplicationCircuit> regleDuplicationCircuit(WorkflowDefinitionRepository circuits) {
        return new RegleSimple<>(TYPE, DuplicationCircuit.class,
                (f, constats) -> {
                    if (f.circuitId() == null || circuits.findById(f.circuitId()).isEmpty()) {
                        constats.refuser("circuitId", "CIRCUIT_INTROUVABLE", "Le circuit à copier n'existe pas.");
                    }
                },
                f -> modele(circuits, f)
                        .map(m -> CleDoublon.probable("intitule", LIBELLE,
                                cle(m.getEntite(), m.getOperation(), f.intituleDeLaCopie(m.getIntitule()))))
                        .orElse(null),
                circuits::memeCircuit);
    }

    private static Optional<WorkflowDefinitionEntity> modele(WorkflowDefinitionRepository circuits, DuplicationCircuit f) {
        return f.circuitId() == null ? Optional.empty() : circuits.findById(f.circuitId());
    }

    /** Cible et intitulé ; en SQL : {@code sodepa_cle(entite) || '|' || sodepa_cle(operation) || '|' || sodepa_cle(intitule)}. */
    static String cle(String entite, String operation, String intitule) {
        return CleMetier.de(RegleSimple.vide(entite) ? "OPERATION" : entite, operation, intitule);
    }

    /** Le circuit est construit et vérifié comme à son enregistrement : ses refus, sur l'ensemble. */
    private static void controler(Constats constats, Runnable verification) {
        try {
            verification.run();
        } catch (ApiException e) {
            constats.refuser(null, e.getCode(), e.getMessage());
        } catch (IllegalArgumentException | IllegalStateException e) {
            constats.refuser(null, "CIRCUIT_INVALIDE", e.getMessage());
        }
    }
}
