package com.sodepa.erp.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.inputs.MakerCheckerMessageInput;
import com.sodepa.erp.audit.application.inputs.WorkflowEventMessageInput;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher.TransactionMessage;
import com.sodepa.erp.audit.infrastructure.listener.AuditRabbitListener;
import com.sodepa.erp.audit.infrastructure.listener.RejeuAuditEnEchec;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.audit.infrastructure.repo.JournalClickHouse;
import com.sodepa.erp.configuration.RabbitMqConfig;
import com.sodepa.erp.configuration.RequestTrackingEvent;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le trajet réel d'une trace d'audit, de RabbitMQ à ClickHouse (#284) : débit, arrêt de ClickHouse, trace refusée et
 * rejeu de la file des échecs.
 */
@Tag("integration")
@DisplayName("Journal d'audit : aucune trace perdue ni écrite deux fois")
class JournalAuditIntegrationTest {

    private static final GenericContainer<?> RABBIT = new GenericContainer<>("rabbitmq:3.13.1-management")
            .withExposedPorts(5672)
            .waitingFor(Wait.forLogMessage(".*Server startup complete.*", 1).withStartupTimeout(Duration.ofMinutes(3)));

    /** Port fixe : un conteneur arrêté puis relancé doit se retrouver à la même adresse. */
    private static final int PORT_CLICKHOUSE = org.springframework.test.util.TestSocketUtils.findAvailableTcpPort();

    private static final GenericContainer<?> CLICKHOUSE = new GenericContainer<>("clickhouse/clickhouse-server:26.7")
            .withEnv("CLICKHOUSE_USER", "audit").withEnv("CLICKHOUSE_PASSWORD", "audit")
            .withExposedPorts(8123)
            .withCreateContainerCmdModifier(c -> c.getHostConfig().withPortBindings(
                    com.github.dockerjava.api.model.PortBinding.parse(PORT_CLICKHOUSE + ":8123")))
            .waitingFor(Wait.forHttp("/ping").forPort(8123).withStartupTimeout(Duration.ofMinutes(3)));

    private static AnnotationConfigApplicationContext contexte;
    private static AuditEventPublisher publication;
    private static RabbitTemplate rabbit;
    private static RabbitAdmin admin;
    private static ClickHouseManager clickHouse;

    @Configuration
    @EnableRabbit
    @Import({RabbitMqConfig.class, AuditRabbitListener.class, JournalClickHouse.class, ClickHouseManager.class,
            RejeuAuditEnEchec.class, AuditEventPublisher.class})
    static class Banc {

        @Bean
        ConnectionFactory connectionFactory() {
            return new CachingConnectionFactory(RABBIT.getHost(), RABBIT.getMappedPort(5672));
        }

        @Bean
        RabbitTemplate rabbitTemplate(ConnectionFactory connexions, MessageConverter convertisseur) {
            RabbitTemplate modele = new RabbitTemplate(connexions);
            modele.setMessageConverter(convertisseur);
            return modele;
        }

        @Bean
        RabbitAdmin rabbitAdmin(ConnectionFactory connexions) {
            return new RabbitAdmin(connexions);
        }

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper().findAndRegisterModules();
        }
    }

    @BeforeAll
    static void demarrer() {
        org.testcontainers.lifecycle.Startables.deepStart(RABBIT, CLICKHOUSE).join();
        contexte = new AnnotationConfigApplicationContext();
        contexte.getEnvironment().getPropertySources().addFirst(new MapPropertySource("banc", Map.of(
                "clickhouse.url", "jdbc:ch://" + CLICKHOUSE.getHost() + ":" + PORT_CLICKHOUSE + "/default?compress=0&decompress=0&connect_timeout=2000&socket_timeout=5000",
                "clickhouse.username", "audit",
                "clickhouse.password", "audit",
                "audit.clickhouse.pause", "500ms")));
        contexte.getBeanFactory().setConversionService(
                org.springframework.boot.convert.ApplicationConversionService.getSharedInstance());
        contexte.register(Banc.class);
        contexte.refresh();
        publication = contexte.getBean(AuditEventPublisher.class);
        rabbit = contexte.getBean(RabbitTemplate.class);
        admin = contexte.getBean(RabbitAdmin.class);
        clickHouse = contexte.getBean(ClickHouseManager.class);
    }

    @AfterAll
    static void arreter() {
        if (contexte != null) {
            contexte.close();
        }
        CLICKHOUSE.stop();
        RABBIT.stop();
    }

    @BeforeEach
    void vider() throws SQLException {
        admin.purgeQueue(RabbitMqConfig.AUDIT_DLQ);
        for (String table : new String[]{"clickhouse_activities", "clickhouse_transactions", "clickhouse_maker_checker",
                "clickhouse_workflow_events"}) {
            executer("TRUNCATE TABLE IF EXISTS " + table);
        }
    }

    @Test
    @DisplayName("5 000 traces déposées d'un coup arrivent en moins d'une minute, une fois chacune")
    void debit() throws SQLException {
        long debut = System.nanoTime();
        for (int i = 0; i < 5_000; i++) {
            publication.publishActivity(appel("/api/essai/" + i));
        }
        attendre(Duration.ofSeconds(60), () -> compter("clickhouse_activities") >= 5_000);
        long duree = Duration.ofNanos(System.nanoTime() - debut).toSeconds();
        assertTrue(duree < 60, "durée : " + duree + " s");
        exactement("clickhouse_activities", 5_000);
    }

    @Test
    @DisplayName("ClickHouse muet pendant une écriture, puis de retour : rien ne manque, rien en double")
    void clickHouseMuet() throws Exception {
        panne(() -> CLICKHOUSE.getDockerClient().pauseContainerCmd(CLICKHOUSE.getContainerId()).exec(),
                () -> CLICKHOUSE.getDockerClient().unpauseContainerCmd(CLICKHOUSE.getContainerId()).exec());
    }

    @Test
    @DisplayName("ClickHouse arrêté puis relancé : rien ne manque, rien en double")
    void clickHouseArrete() throws Exception {
        panne(() -> CLICKHOUSE.getDockerClient().stopContainerCmd(CLICKHOUSE.getContainerId()).exec(),
                () -> CLICKHOUSE.getDockerClient().startContainerCmd(CLICKHOUSE.getContainerId()).exec());
    }

    private static void panne(Runnable couper, Runnable retablir) throws Exception {
        for (int i = 0; i < 300; i++) {
            publication.publishActivity(appel("/api/avant/" + i));
        }
        couper.run();
        try {
            for (int i = 0; i < 700; i++) {
                publication.publishActivity(appel("/api/pendant/" + i));
                publication.publishWorkflowEvent(circuit());
            }
            // Plus que le délai de réponse (5 s) : des lots échouent, puis se représentent.
            Thread.sleep(15_000);
        } finally {
            retablir.run();
        }
        attendre(Duration.ofSeconds(90), () -> compter("clickhouse_activities") >= 1_000
                && compter("clickhouse_workflow_events") >= 700);
        // Un doublon arriverait après coup : attendre que plus rien ne circule.
        Thread.sleep(3_000);
        exactement("clickhouse_activities", 1_000);
        exactement("clickhouse_workflow_events", 700);
        assertEquals(0, enFile(RabbitMqConfig.AUDIT_DLQ));
    }

    @Test
    @DisplayName("Un lot refusé garde ses bonnes traces ; la mauvaise va dans la file des échecs")
    void traceRefusee() throws Exception {
        for (int i = 0; i < 60; i++) {
            // Decimal(18,4) : ce montant ne tient pas dans la colonne.
            publication.publishTransaction(ecriture(i == 37 ? new BigDecimal("1e30") : BigDecimal.TEN));
        }
        rabbit.send(RabbitMqConfig.AUDIT_EXCHANGE, RabbitMqConfig.ROUTING_TRANSACTION, MessageBuilder
                .withBody("pas du json".getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON).build());
        attendre(Duration.ofSeconds(60), () -> compter("clickhouse_transactions") >= 59 && enFile(RabbitMqConfig.AUDIT_DLQ) == 2);
        exactement("clickhouse_transactions", 59);
    }

    @Test
    @DisplayName("Les traces déjà dans la file des échecs se rejouent ; celles d'autres modules y restent")
    void rejeu() throws Exception {
        for (int i = 0; i < 40; i++) {
            enEchec(RabbitMqConfig.ROUTING_MAKER_CHECKER, MakerCheckerMessageInput.builder().id(UUID.randomUUID())
                    .entityName("BUDGET_LIGNE").entityPk("" + i).payload("{}").maker_id("a").checker_id("b")
                    .timestamp(LocalDateTime.now()).build());
        }
        enEchec("audit.ged", Map.of("autre", "module"));
        attendre(Duration.ofSeconds(20), () -> enFile(RabbitMqConfig.AUDIT_DLQ) == 41);

        assertEquals(40, contexte.getBean(RejeuAuditEnEchec.class).rejouer());

        attendre(Duration.ofSeconds(60), () -> compter("clickhouse_maker_checker") >= 40 && enFile(RabbitMqConfig.AUDIT_DLQ) == 1);
        exactement("clickhouse_maker_checker", 40);
    }

    @Test
    @DisplayName("Une trace déjà écrite puis représentée ne s'écrit pas deux fois")
    void pasDeDoublon() throws Exception {
        TransactionMessage ecriture = ecriture(BigDecimal.ONE);
        publication.publishTransaction(ecriture);
        attendre(Duration.ofSeconds(30), () -> compter("clickhouse_transactions") == 1);
        enEchec(RabbitMqConfig.ROUTING_TRANSACTION, ecriture);
        attendre(Duration.ofSeconds(20), () -> enFile(RabbitMqConfig.AUDIT_DLQ) == 1);
        assertEquals(1, contexte.getBean(RejeuAuditEnEchec.class).rejouer());
        publication.publishTransaction(ecriture(BigDecimal.TWO));
        attendre(Duration.ofSeconds(30), () -> compter("clickhouse_transactions") >= 2);
        Thread.sleep(2_000);
        exactement("clickhouse_transactions", 2);
    }

    private static void enEchec(String cle, Object contenu) {
        rabbit.convertAndSend(RabbitMqConfig.AUDIT_DLX_EXCHANGE, RabbitMqConfig.ROUTING_DLQ, contenu, (Message m) -> {
            m.getMessageProperties().setHeader("x-original-routingKey", cle);
            m.getMessageProperties().setHeader("x-exception-message", "Connection refused");
            return m;
        });
    }

    private static RequestTrackingEvent appel(String uri) {
        return new RequestTrackingEvent(UUID.randomUUID().toString(), null, Instant.now(), "GET", uri, null, "127.0.0.1",
                "essai", null, "{}", null, 200, "{}", null, 3);
    }

    private static TransactionMessage ecriture(BigDecimal debit) {
        return new TransactionMessage(UUID.randomUUID(), "601000", debit, BigDecimal.ZERO, "Essai", LocalDate.now(), null);
    }

    private static WorkflowEventMessageInput circuit() {
        return WorkflowEventMessageInput.builder().id(UUID.randomUUID()).actionType("APPROUVER")
                .timestamp(LocalDateTime.now()).build();
    }

    private static void exactement(String table, long attendu) throws SQLException {
        try (Connection c = clickHouse.getConnection(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT count(), uniqExact(id) FROM " + table)) {
            r.next();
            assertEquals(attendu, r.getLong(1), table + " : lignes");
            assertEquals(attendu, r.getLong(2), table + " : identifiants distincts");
        }
    }

    private static long compter(String table) {
        try (Connection c = clickHouse.getConnection(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT count() FROM " + table)) {
            r.next();
            return r.getLong(1);
        } catch (SQLException e) {
            return -1;
        }
    }

    private static void executer(String sql) throws SQLException {
        try (Connection c = clickHouse.getConnection(); Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    private static long enFile(String file) {
        return admin.getQueueInfo(file).getMessageCount();
    }

    private static void attendre(Duration maximum, BooleanSupplier condition) {
        long fin = System.nanoTime() + maximum.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > fin) {
                throw new AssertionError("Condition non atteinte en " + maximum);
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
