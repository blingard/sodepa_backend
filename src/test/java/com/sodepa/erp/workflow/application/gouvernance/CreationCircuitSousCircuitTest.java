package com.sodepa.erp.workflow.application.gouvernance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.operations.RegleOperation;
import com.sodepa.erp.workflow.application.operations.SousCircuit;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La création et la copie d'un circuit sont des opérations sous circuit qui créent une entité CIRCUIT. */
class CreationCircuitSousCircuitTest {

    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

    @Test
    @DisplayName("créer et dupliquer un circuit passent par le contrôle unique de la création d'un CIRCUIT")
    void operationsDeCreation() throws NoSuchMethodException {
        RegleOperation creer = RegleOperation.de(GouvernanceCircuits.class
                .getMethod("creer", CreerWorkflowDefinitionRequest.class).getAnnotation(SousCircuit.class));
        RegleOperation dupliquer = RegleOperation.de(GouvernanceCircuits.class
                .getMethod("dupliquer", DuplicationCircuit.class).getAnnotation(SousCircuit.class));

        assertTrue(creer.creeUneEntite());
        assertEquals(ReglesCreationCircuit.TYPE, creer.creation());
        assertEquals(Permissions.WORKFLOW_CIRCUIT_CREER, creer.decision());
        assertEquals(ReglesCreationCircuit.TYPE, dupliquer.creation());
        assertEquals(Permissions.WORKFLOW_CIRCUIT_DUPLIQUER, dupliquer.decision());
        assertFalse(GouvernanceCircuits.OPERATIONS.contains(GouvernanceCircuits.CREER),
                "une création ne verrouille aucun circuit existant");
    }

    @Test
    @DisplayName("la demande se relit telle qu'elle a été faite, sans le motif, qui suit la demande")
    @SuppressWarnings("unchecked")
    void demandeRelue() {
        CreerWorkflowDefinitionRequest demande = CreerWorkflowDefinitionRequest.builder().intitule("Création d'un tiers")
                .entite("TIERS").domaine(WorkflowDomaine.FINANCE).actif(false).motifDoublon("homonyme")
                .etapes(List.of(CreerWorkflowDefinitionRequest.CreerEtapeDefinitionRequest.builder().ordre(1)
                        .intitule("Visa").build()))
                .build();
        Map<String, Object> charge = json.convertValue(demande, Map.class);
        assertEquals("homonyme", charge.get("motifDoublon"));
        charge.remove("motifDoublon");

        CreerWorkflowDefinitionRequest relue = json.convertValue(charge, CreerWorkflowDefinitionRequest.class);
        assertEquals("Création d'un tiers", relue.getIntitule());
        assertFalse(relue.isActif());
        assertEquals(1, relue.getEtapes().size());
        assertEquals(null, relue.getMotifDoublon());
    }

    @Test
    @DisplayName("la copie prend l'intitulé demandé, sinon celui du modèle suivi de « (copie) »")
    void intituleDeLaCopie() {
        assertEquals("Achats (copie)", new DuplicationCircuit(UUID.randomUUID(), null, null).intituleDeLaCopie("Achats"));
        assertEquals("Achats 2027", new DuplicationCircuit(UUID.randomUUID(), " Achats 2027 ", null).intituleDeLaCopie("Achats"));
    }
}
