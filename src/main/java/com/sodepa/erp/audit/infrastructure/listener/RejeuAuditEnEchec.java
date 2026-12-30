package com.sodepa.erp.audit.infrastructure.listener;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.GetResponse;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.configuration.RabbitMqConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Représente les traces de la file des échecs d'audit (#284).
 *
 * <p>Rien ne relisait {@code sodepa.audit.dlq} : une trace refusée pendant une hésitation de ClickHouse n'arrivait
 * jamais au journal. Dès que ClickHouse répond, chaque trace retourne dans sa file d'origine. Après quelques rejeux
 * sans succès, elle reste dans la file des échecs, où un administrateur peut la lire : elle n'est jamais effacée.</p>
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class RejeuAuditEnEchec {

    /** En-tête : nombre de fois que la trace a été représentée. */
    public static final String REJEUX = "x-sodepa-rejeux";

    private static final String CLE_ORIGINE = "x-original-routingKey";
    /** Seules les traces d'audit se rejouent : la file reçoit aussi des échecs de notification ou de GED, qui ont leur propre reprise. */
    private static final Set<String> CLES = Set.of(RabbitMqConfig.ROUTING_ACTIVITY, RabbitMqConfig.ROUTING_TRANSACTION,
            RabbitMqConfig.ROUTING_MAKER_CHECKER, RabbitMqConfig.ROUTING_WORKFLOW);
    private static final int PAR_PASSAGE = 5_000;

    private final RabbitTemplate rabbit;
    private final ClickHouseManager clickHouse;

    @Value("${audit.rejeu.maximum:3}")
    private int maximum = 3;

    @Scheduled(cron = "${audit.rejeu.cron:30 */5 * * * *}")
    @SchedulerLock(name = "rejeuAuditEnEchec", lockAtMostFor = "PT5M", lockAtLeastFor = "PT5S")
    public void rejouerPeriodiquement() {
        rejouer();
    }

    /** Représente les traces en échec ; rend leur nombre. */
    public int rejouer() {
        if (!clickHouse.probeAvailability()) {
            return 0;
        }
        Integer rejouees = rabbit.execute(this::rejouer);
        if (rejouees != null && rejouees > 0) {
            log.info("[AUDIT] {} trace(s) de la file des échecs représentée(s).", rejouees);
        }
        return rejouees != null ? rejouees : 0;
    }

    private int rejouer(Channel canal) throws IOException {
        long reste = canal.messageCount(RabbitMqConfig.AUDIT_DLQ);
        List<Long> gardes = new ArrayList<>();
        int rejouees = 0;
        try {
            for (; reste > 0 && rejouees < PAR_PASSAGE; reste--) {
                GetResponse message = canal.basicGet(RabbitMqConfig.AUDIT_DLQ, false);
                if (message == null) {
                    break;
                }
                long etiquette = message.getEnvelope().getDeliveryTag();
                Map<String, Object> entetes = message.getProps().getHeaders() != null
                        ? new HashMap<>(message.getProps().getHeaders()) : new HashMap<>();
                String cle = String.valueOf(entetes.get(CLE_ORIGINE));
                int fois = entetes.get(REJEUX) instanceof Number n ? n.intValue() : 0;
                if (!CLES.contains(cle) || fois >= maximum) {
                    gardes.add(etiquette);
                    continue;
                }
                entetes.keySet().removeIf(e -> e.startsWith("x-original-") || e.startsWith("x-exception-"));
                entetes.put(REJEUX, fois + 1);
                AMQP.BasicProperties proprietes = message.getProps().builder().headers(entetes).build();
                // Même canal : RabbitMQ traite la publication avant l'accusé. Une coupure entre les deux rejoue la
                // trace une fois de plus, sans doublon au journal (voir JournalClickHouse).
                canal.basicPublish(RabbitMqConfig.AUDIT_EXCHANGE, cle, proprietes, message.getBody());
                canal.basicAck(etiquette, false);
                rejouees++;
            }
        } finally {
            // Gardées jusqu'ici pour ne pas les relire en boucle, puis rendues à leur place dans la file.
            for (long etiquette : gardes) {
                canal.basicNack(etiquette, false, true);
            }
        }
        return rejouees;
    }
}
