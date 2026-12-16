package com.sodepa.erp.workflow.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.sodepa.erp.workflow.infrastructure.repo.WorkflowTacheRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class MetriquesWorkflowTest {

    @Test
    void releveParCircuitToutesVersionsConfondues() {
        WorkflowTacheRepository taches = mock(WorkflowTacheRepository.class);
        Instant ancienne = Instant.now().minus(Duration.ofHours(3));
        when(taches.statistiquesEnAttente(any())).thenReturn(List.of(
                new Object[]{"WF-TIERS", 2L, 1L, Instant.now()},
                new Object[]{"WF-TIERS#v1-1a2b3c4d", 1L, 0L, ancienne},
                new Object[]{"WF-BANQUE", 4L, null, null}));
        SimpleMeterRegistry registre = new SimpleMeterRegistry();

        new MetriquesWorkflow(taches, registre).relever();

        assertThat(registre.get("sodepa.workflow.taches.en_attente").tag("circuit", "WF-TIERS").gauge().value()).isEqualTo(3);
        assertThat(registre.get("sodepa.workflow.taches.en_retard").tag("circuit", "WF-TIERS").gauge().value()).isEqualTo(1);
        assertThat(registre.get("sodepa.workflow.taches.attente_max").tag("circuit", "WF-TIERS").gauge().value())
                .isGreaterThanOrEqualTo(3 * 3600 - 5);
        assertThat(registre.get("sodepa.workflow.taches.en_attente").tag("circuit", "WF-BANQUE").gauge().value()).isEqualTo(4);
    }

    @Test
    void codeCircuit() {
        assertThat(MetriquesWorkflow.codeCircuit("WF-X#v2-1a2b3c4d")).isEqualTo("WF-X");
        assertThat(MetriquesWorkflow.codeCircuit("WF-X")).isEqualTo("WF-X");
        assertThat(MetriquesWorkflow.codeCircuit(null)).isEqualTo("inconnu");
    }
}
