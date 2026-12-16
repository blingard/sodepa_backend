package com.sodepa.erp.ged;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.configuration.RabbitMqConfig;
import com.sodepa.erp.ged.adapters.sodepa.ClickHouseGedAnalyticsAdapter;
import com.sodepa.erp.ged.adapters.sodepa.GedAuditDispatchMessage;
import com.sodepa.erp.ged.adapters.sodepa.GedAuditOutboxCreatedEvent;
import com.sodepa.erp.ged.adapters.sodepa.GedAuditOutboxEventListener;
import com.sodepa.erp.ged.adapters.sodepa.GedAuditOutboxReplayScheduler;
import com.sodepa.erp.ged.adapters.sodepa.GedAuditRabbitListener;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.infrastructure.analytics.PostgresGedAuditAnalyticsAdapter;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditOutboxEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditOutboxRepository;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("Résilience Outbox ClickHouse, RabbitMQ et repli PostgreSQL chaîné SHA-256")
class GedClickHouseOutboxTest {

    @Test
    @DisplayName("ClickHouseGedAnalyticsAdapter conserve l'Outbox si ClickHouse échoue puis rejoue avec succès")
    void clickHouseOutboxSurvivesOutageAndReplaysCleanly() throws Exception {
        GedAuditOutboxRepository outboxRepo = mock(GedAuditOutboxRepository.class);
        ClickHouseManager clickHouseManager = mock(ClickHouseManager.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

        ClickHouseGedAnalyticsAdapter adapter = new ClickHouseGedAnalyticsAdapter(
                outboxRepo, clickHouseManager, publisher, objectMapper);

        when(outboxRepo.save(any(GedAuditOutboxEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        UUID docId = UUID.randomUUID();
        adapter.recordAuditEvent(new GedAuditAnalyticsPort.GedAnalyticsAuditEvent(
                UUID.randomUUID(),
                "default",
                docId,
                null,
                "PUBLIC_DOWNLOAD",
                "ANONYMOUS",
                "ANONYMOUS",
                "DG",
                ConfidentialityLevel.PUBLIC_EXTERNE,
                DocumentLifecycleStatus.VALIDE_PUBLIE,
                true,
                true,
                "127.0.0.1",
                Map.of("slug", "ao-2026-001"),
                Instant.now()
        ));

        ArgumentCaptor<GedAuditOutboxEntity> savedCaptor = ArgumentCaptor.forClass(GedAuditOutboxEntity.class);
        verify(outboxRepo).save(savedCaptor.capture());
        GedAuditOutboxEntity stored = savedCaptor.getValue();
        assertThat(stored.isSynced()).isFalse();
        assertThat(stored.getEventType()).isEqualTo("AUDIT_EVENT");

        ArgumentCaptor<GedAuditOutboxCreatedEvent> eventCaptor = ArgumentCaptor.forClass(GedAuditOutboxCreatedEvent.class);
        verify(publisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().outboxId()).isEqualTo(stored.getId());

        // Simulation : ClickHouse tombe au moment de la consommation RabbitMQ
        when(outboxRepo.findById(stored.getId())).thenReturn(Optional.of(stored));
        doThrow(new SQLException("ClickHouse unreachable"))
                .when(clickHouseManager)
                .saveGedAuditEvent(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                        anyBoolean(), anyBoolean(), any(), any(), any());

        GedAuditRabbitListener rabbitListener = new GedAuditRabbitListener(adapter);
        rabbitListener.consumeGedAudit(new GedAuditDispatchMessage(stored.getId(), stored.getEventType()));

        assertThat(stored.isSynced()).isFalse();
        assertThat(stored.getRetryCount()).isEqualTo(1);
        assertThat(stored.getLastError()).contains("SQLException");

        // Rejeu Scheduler tant que probeAvailability() = false -> ne tente pas d'écrire
        GedProperties properties = new GedProperties();
        GedAuditOutboxReplayScheduler scheduler = new GedAuditOutboxReplayScheduler(
                outboxRepo, clickHouseManager, adapter, properties);
        when(outboxRepo.findBySyncedFalseAndRetryCountLessThanOrderByCreatedAtAsc(eq(5), any(Pageable.class)))
                .thenReturn(List.of(stored));
        when(clickHouseManager.probeAvailability()).thenReturn(false);

        scheduler.replayPendingGedAnalytics();
        assertThat(stored.isSynced()).isFalse();

        // ClickHouse revient -> rejeu réussit et marque synced=true
        org.mockito.Mockito.doNothing().when(clickHouseManager)
                .saveGedAuditEvent(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                        anyBoolean(), anyBoolean(), any(), any(), any());
        when(clickHouseManager.probeAvailability()).thenReturn(true);

        scheduler.replayPendingGedAnalytics();
        assertThat(stored.isSynced()).isTrue();
        assertThat(stored.getSyncedAt()).isNotNull();
        assertThat(stored.getLastError()).isNull();
    }

    @Test
    @DisplayName("GedAuditOutboxEventListener reste non bloquant quand RabbitMQ est arrêté")
    void outboxEventListenerDoesNotThrowWhenRabbitIsDown() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        doThrow(new AmqpConnectException(new RuntimeException("broker down")))
                .when(rabbitTemplate)
                .convertAndSend(eq(RabbitMqConfig.AUDIT_EXCHANGE), eq(RabbitMqConfig.ROUTING_GED_AUDIT), any(Object.class));

        GedAuditOutboxEventListener listener = new GedAuditOutboxEventListener(rabbitTemplate);
        listener.onOutboxCreated(new GedAuditOutboxCreatedEvent(UUID.randomUUID(), "AUDIT_EVENT"));

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMqConfig.AUDIT_EXCHANGE), eq(RabbitMqConfig.ROUTING_GED_AUDIT), any(Object.class));
    }

    @Test
    @DisplayName("PostgresGedAuditAnalyticsAdapter chaîne les empreintes SHA-256 et borne la limite de lecture")
    void postgresFallbackChainsSha256AndClampsQueryLimit() {
        GedAuditEvenementRepository repo = mock(GedAuditEvenementRepository.class);
        PostgresGedAuditAnalyticsAdapter adapter = new PostgresGedAuditAnalyticsAdapter(repo);

        when(repo.findTopByOrderByHorodatageDescIdDesc()).thenReturn(Optional.empty());
        when(repo.save(any(GedAuditEvenementEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        adapter.recordAuditEvent(new GedAuditAnalyticsPort.GedAnalyticsAuditEvent(
                UUID.randomUUID(), "default", UUID.randomUUID(), null, "DOCUMENT_CREATED",
                "u1", "user1", "DG", ConfidentialityLevel.PUBLIC_INTERNE, DocumentLifecycleStatus.BROUILLON,
                false, true, "10.0.0.1", Map.of("step", 1), Instant.now()));

        ArgumentCaptor<GedAuditEvenementEntity> captor = ArgumentCaptor.forClass(GedAuditEvenementEntity.class);
        verify(repo).save(captor.capture());
        String firstHash = captor.getValue().getHashChainage();
        assertThat(firstHash).hasSize(64);

        when(repo.findTopByOrderByHorodatageDescIdDesc()).thenReturn(Optional.of(captor.getValue()));
        adapter.recordAuditEvent(new GedAuditAnalyticsPort.GedAnalyticsAuditEvent(
                UUID.randomUUID(), "default", UUID.randomUUID(), null, "DOCUMENT_READ",
                "u2", "user2", "DAF", ConfidentialityLevel.TRES_CONFIDENTIEL, DocumentLifecycleStatus.VALIDE_PUBLIE,
                false, true, "10.0.0.2", Map.of("step", 2), Instant.now()));

        verify(repo, org.mockito.Mockito.times(2)).save(captor.capture());
        String secondHash = captor.getValue().getHashChainage();
        assertThat(secondHash).hasSize(64).isNotEqualTo(firstHash);

        when(repo.findByTenantIdOrderByHorodatageDesc(eq("default"), any(Pageable.class))).thenReturn(List.of());
        adapter.queryRecentAuditEvents("default", 99999);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(repo).findByTenantIdOrderByHorodatageDesc(eq("default"), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(500);
        verify(repo, never()).findByOrderByHorodatageDesc(any());
    }
}
