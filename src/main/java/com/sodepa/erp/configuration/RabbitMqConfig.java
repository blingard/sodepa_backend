package com.sodepa.erp.configuration;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.SmartMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration AMQP pour RabbitMQ déclarant les échangeurs, les files d'attente, la DLQ et la sérialisation JSON.
 */
@Configuration
@Slf4j
public class RabbitMqConfig {

    public static final String AUDIT_EXCHANGE = "sodepa.audit.exchange";
    public static final String AUDIT_DLX_EXCHANGE = "sodepa.audit.dlx";
    public static final String TRANSACTIONS_QUEUE = "sodepa.audit.transactions.queue";
    public static final String ACTIVITIES_QUEUE = "sodepa.audit.activities.queue";
    public static final String AUDIT_DLQ = "sodepa.audit.dlq";

    public static final String MAKER_CHECKER_QUEUE = "sodepa.audit.makerchecker.queue";
    public static final String WORKFLOW_QUEUE = "sodepa.audit.workflow.queue";
    public static final String GED_AUDIT_QUEUE = "sodepa.ged.audit.queue";

    public static final String ROUTING_TRANSACTION = "audit.transaction";
    public static final String ROUTING_ACTIVITY = "audit.activity";
    public static final String ROUTING_MAKER_CHECKER = "audit.makerchecker";
    public static final String ROUTING_WORKFLOW = "audit.workflow";
    public static final String ROUTING_GED_AUDIT = "audit.ged";
    public static final String ROUTING_DLQ = "audit.dlq";

    /** Fabrique des consommateurs d'audit : des lots, et un lot non écrit retourne dans sa file. */
    public static final String FABRIQUE_AUDIT = "fabriqueAuditParLots";

    public static final String NOTIF_EXCHANGE = "sodepa.notifications.exchange";
    public static final String NOTIF_DLX_EXCHANGE = "sodepa.notifications.dlx";
    public static final String NOTIF_QUEUE = "sodepa.notifications.queue";
    public static final String NOTIF_DLQ = "sodepa.notifications.dlq";
    public static final String ROUTING_NOTIF_WILDCARD = "notif.dispatch.#";
    public static final String ROUTING_NOTIF_DLQ = "notif.dlq";

    public static final String GED_PIPELINE_EXCHANGE = "sodepa.ged.pipeline.exchange";
    public static final String GED_PIPELINE_DLX = "sodepa.ged.pipeline.dlx";
    public static final String GED_OCR_QUEUE = "sodepa.ged.ocr.queue";
    public static final String GED_INDEX_QUEUE = "sodepa.ged.index.queue";
    public static final String GED_PIPELINE_DLQ = "sodepa.ged.pipeline.dlq";
    public static final String ROUTING_GED_OCR = "ged.ocr.extract";
    public static final String ROUTING_GED_INDEX = "ged.search.index";
    public static final String ROUTING_GED_PIPELINE_DLQ = "ged.pipeline.dlq";

    /**
     * Déclare l'échangeur principal de type Topic pour router les messages d'audit.
     * 
     * @return le TopicExchange
     */
    @Bean
    public TopicExchange auditExchange() {
        return new TopicExchange(AUDIT_EXCHANGE);
    }

    /**
     * Déclare la file d'attente pour la réplication analytique des transactions comptables.
     * 
     * @return la Queue
     */
    @Bean
    public Queue transactionsQueue() {
        return QueueBuilder.durable(TRANSACTIONS_QUEUE).build();
    }

    /**
     * Déclare la file d'attente pour le tracking des actions utilisateurs.
     * 
     * @return la Queue
     */
    @Bean
    public Queue activitiesQueue() {
        return QueueBuilder.durable(ACTIVITIES_QUEUE).build();
    }

    /**
     * Lie la file des transactions à l'échangeur avec la clé de routage spécifique.
     */
    @Bean
    public Binding bindingTransactions(Queue transactionsQueue, TopicExchange auditExchange) {
        return BindingBuilder.bind(transactionsQueue).to(auditExchange).with(ROUTING_TRANSACTION);
    }

    /**
     * Lie la file d'activité utilisateur à l'échangeur avec la clé de routage spécifique.
     */
    @Bean
    public Binding bindingActivities(Queue activitiesQueue, TopicExchange auditExchange) {
        return BindingBuilder.bind(activitiesQueue).to(auditExchange).with(ROUTING_ACTIVITY);
    }

    /**
     * Déclare la file d'attente pour l'audit des événements Maker-Checker.
     *
     * @return la Queue
     */
    @Bean
    public Queue makerCheckerQueue() {
        return QueueBuilder.durable(MAKER_CHECKER_QUEUE).build();
    }

    /**
     * Lie la file Maker-Checker à l'échangeur avec la clé de routage spécifique.
     */
    @Bean
    public Binding bindingMakerChecker(Queue makerCheckerQueue, TopicExchange auditExchange) {
        return BindingBuilder.bind(makerCheckerQueue).to(auditExchange).with(ROUTING_MAKER_CHECKER);
    }

    /** File des événements de circuits de validation. */
    @Bean
    public Queue workflowAuditQueue() {
        return QueueBuilder.durable(WORKFLOW_QUEUE).build();
    }

    @Bean
    public Binding bindingWorkflowAudit(Queue workflowAuditQueue, TopicExchange auditExchange) {
        return BindingBuilder.bind(workflowAuditQueue).to(auditExchange).with(ROUTING_WORKFLOW);
    }

    /**
     * Consommateurs d'audit (#284). Le lot part quand il est plein ou après une seconde. Pas de nouvel essai
     * intercepté ici : le consommateur distingue lui-même un ClickHouse arrêté, qu'on attend, d'une trace refusée.
     */
    @Bean(FABRIQUE_AUDIT)
    public SimpleRabbitListenerContainerFactory fabriqueAuditParLots(
            ConnectionFactory connectionFactory, @Value("${audit.clickhouse.lot:250}") int lot) {
        SimpleRabbitListenerContainerFactory fabrique = new SimpleRabbitListenerContainerFactory();
        fabrique.setConnectionFactory(connectionFactory);
        fabrique.setBatchListener(true);
        fabrique.setConsumerBatchEnabled(true);
        fabrique.setBatchSize(lot);
        fabrique.setPrefetchCount(lot);
        fabrique.setBatchReceiveTimeout(1_000L);
        fabrique.setDefaultRequeueRejected(true);
        // L'attente de ClickHouse est déjà journalisée une fois par le consommateur : pas de trace d'erreur à chaque essai.
        fabrique.setErrorHandler(e -> log.debug("[AUDIT] Lot remis en file : {}", e.getMessage()));
        return fabrique;
    }

    /**
     * File d'attente durable dédiée à la réplication analytique GED / Service Courrier vers ClickHouse.
     */
    @Bean
    public Queue gedAuditQueue() {
        return QueueBuilder.durable(GED_AUDIT_QUEUE)
                .deadLetterExchange(AUDIT_DLX_EXCHANGE)
                .deadLetterRoutingKey(ROUTING_DLQ)
                .build();
    }

    /**
     * Lie la file d'audit GED à l'échangeur d'audit avec la clé de routage dédiée.
     */
    @Bean
    public Binding bindingGedAudit(Queue gedAuditQueue, TopicExchange auditExchange) {
        return BindingBuilder.bind(gedAuditQueue).to(auditExchange).with(ROUTING_GED_AUDIT);
    }

    /**
     * Configure la sérialisation des messages en JSON pour la transmission AMQP.
     * 
     * @return le MessageConverter configuré avec Jackson
     */
    @Bean
    public DirectExchange auditDeadLetterExchange() {
        return new DirectExchange(AUDIT_DLX_EXCHANGE);
    }

    @Bean
    public Queue auditDeadLetterQueue() {
        return QueueBuilder.durable(AUDIT_DLQ).build();
    }

    @Bean
    public Binding bindingDeadLetterQueue(Queue auditDeadLetterQueue, DirectExchange auditDeadLetterExchange) {
        return BindingBuilder.bind(auditDeadLetterQueue).to(auditDeadLetterExchange).with(ROUTING_DLQ);
    }

    @Bean
    public MessageRecoverer messageRecoverer(RabbitTemplate rabbitTemplate) {
        return new RepublishMessageRecoverer(rabbitTemplate, AUDIT_DLX_EXCHANGE, ROUTING_DLQ);
    }

    @Bean
    public SmartMessageConverter messageConverter() {
        Jackson2JsonMessageConverter convertisseur = new Jackson2JsonMessageConverter();
        // Un identifiant par message : une trace représentée après une coupure ne s'écrit pas deux fois au journal.
        convertisseur.setCreateMessageIds(true);
        return convertisseur;
    }

    @Bean
    public TopicExchange notificationsExchange() {
        return new TopicExchange(NOTIF_EXCHANGE);
    }

    @Bean
    public DirectExchange notificationsDeadLetterExchange() {
        return new DirectExchange(NOTIF_DLX_EXCHANGE);
    }

    @Bean
    public Queue notificationsQueue() {
        return QueueBuilder.durable(NOTIF_QUEUE)
                .deadLetterExchange(NOTIF_DLX_EXCHANGE)
                .deadLetterRoutingKey(ROUTING_NOTIF_DLQ)
                .build();
    }

    @Bean
    public Queue notificationsDeadLetterQueue() {
        return QueueBuilder.durable(NOTIF_DLQ).build();
    }

    @Bean
    public Binding bindingNotifications(Queue notificationsQueue, TopicExchange notificationsExchange) {
        return BindingBuilder.bind(notificationsQueue).to(notificationsExchange).with(ROUTING_NOTIF_WILDCARD);
    }

    @Bean
    public Binding bindingNotificationsDeadLetter(Queue notificationsDeadLetterQueue, DirectExchange notificationsDeadLetterExchange) {
        return BindingBuilder.bind(notificationsDeadLetterQueue).to(notificationsDeadLetterExchange).with(ROUTING_NOTIF_DLQ);
    }

    @Bean
    public TopicExchange gedPipelineExchange() {
        return new TopicExchange(GED_PIPELINE_EXCHANGE);
    }

    @Bean
    public DirectExchange gedPipelineDeadLetterExchange() {
        return new DirectExchange(GED_PIPELINE_DLX);
    }

    @Bean
    public Queue gedOcrQueue() {
        return QueueBuilder.durable(GED_OCR_QUEUE)
                .deadLetterExchange(GED_PIPELINE_DLX)
                .deadLetterRoutingKey(ROUTING_GED_PIPELINE_DLQ)
                .build();
    }

    @Bean
    public Queue gedIndexQueue() {
        return QueueBuilder.durable(GED_INDEX_QUEUE)
                .deadLetterExchange(GED_PIPELINE_DLX)
                .deadLetterRoutingKey(ROUTING_GED_PIPELINE_DLQ)
                .build();
    }

    @Bean
    public Queue gedPipelineDeadLetterQueue() {
        return QueueBuilder.durable(GED_PIPELINE_DLQ).build();
    }

    @Bean
    public Binding bindingGedOcr(Queue gedOcrQueue, TopicExchange gedPipelineExchange) {
        return BindingBuilder.bind(gedOcrQueue).to(gedPipelineExchange).with(ROUTING_GED_OCR);
    }

    @Bean
    public Binding bindingGedIndex(Queue gedIndexQueue, TopicExchange gedPipelineExchange) {
        return BindingBuilder.bind(gedIndexQueue).to(gedPipelineExchange).with(ROUTING_GED_INDEX);
    }

    @Bean
    public Binding bindingGedPipelineDeadLetter(Queue gedPipelineDeadLetterQueue, DirectExchange gedPipelineDeadLetterExchange) {
        return BindingBuilder.bind(gedPipelineDeadLetterQueue).to(gedPipelineDeadLetterExchange).with(ROUTING_GED_PIPELINE_DLQ);
    }
}
