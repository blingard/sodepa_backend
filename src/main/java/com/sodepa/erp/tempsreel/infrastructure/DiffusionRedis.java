package com.sodepa.erp.tempsreel.infrastructure;

import com.sodepa.erp.tempsreel.application.FluxOuverts;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import com.sodepa.erp.utils.UserManagementEnginePort;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Porte les signaux d'un serveur de l'application à tous les autres, par un
 * canal Redis.
 * <p>
 * Redis absent, rien ne s'arrête : les écrans branchés sur ce serveur sont
 * prévenus directement, et l'abonnement reprend dès que Redis répond.
 * </p>
 */
@Slf4j
@Component
public class DiffusionRedis implements SignauxTempsReel.Diffusion {

    static final String CANAL = "sodepa:temps-reel";
    private static final long REPRISE_MS = 10_000;

    private final StringRedisTemplate redis;
    private final FluxOuverts flux;
    private final UserManagementEnginePort droits;
    private final RedisMessageListenerContainer ecoute = new RedisMessageListenerContainer();
    private volatile boolean arret;

    public DiffusionRedis(StringRedisTemplate redis, RedisConnectionFactory connexions, FluxOuverts flux,
                          UserManagementEnginePort droits) {
        this.redis = redis;
        this.flux = flux;
        this.droits = droits;
        ecoute.setConnectionFactory(connexions);
        ecoute.setRecoveryInterval(REPRISE_MS);
        ecoute.setErrorHandler(e -> log.warn("Signal temps réel illisible : {}", e.getMessage()));
        ecoute.addMessageListener((message, motif) ->
                recevoir(new String(message.getBody(), StandardCharsets.UTF_8)), new ChannelTopic(CANAL));
    }

    /** S'abonne à part, sans retenir le démarrage si Redis ne répond pas encore. */
    @EventListener(ApplicationReadyEvent.class)
    public void abonner() {
        Thread.ofPlatform().daemon().name("temps-reel-abonnement").start(() -> {
            ecoute.afterPropertiesSet();
            while (!arret && !ecoute.isListening()) {
                try {
                    ecoute.start();
                } catch (RuntimeException e) {
                    log.warn("Temps réel : Redis ne répond pas, nouvel essai dans {} s.", REPRISE_MS / 1000);
                    ecoute.stop();
                    if (!attendre()) {
                        return;
                    }
                }
            }
        });
    }

    private static boolean attendre() {
        try {
            Thread.sleep(REPRISE_MS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override
    public void diffuser(Sujet sujet, Set<UUID> comptes) {
        boolean parti = false;
        try {
            redis.convertAndSend(CANAL, ecrire(sujet, comptes));
            parti = true;
        } catch (RuntimeException e) {
            log.warn("Temps réel : signal {} non transmis aux autres serveurs : {}", sujet, e.getMessage());
        }
        if (!parti || !ecoute.isListening()) {
            livrer(sujet, comptes);
        }
    }

    /** {@code SUJET|compte,compte} ; rien après la barre : tous les comptes. */
    static String ecrire(Sujet sujet, Set<UUID> comptes) {
        return sujet.name() + "|" + comptes.stream().map(UUID::toString).collect(Collectors.joining(","));
    }

    void recevoir(String message) {
        int barre = message.indexOf('|');
        Sujet sujet = Sujet.valueOf(message.substring(0, barre));
        String reste = message.substring(barre + 1);
        livrer(sujet, reste.isEmpty() ? Set.of()
                : Arrays.stream(reste.split(",")).map(UUID::fromString).collect(Collectors.toSet()));
    }

    /** Les droits gardés en mémoire s'oublient d'abord : l'écran prévenu les relit aussitôt. */
    private void livrer(Sujet sujet, Set<UUID> comptes) {
        if (sujet == Sujet.DROITS) {
            if (comptes.isEmpty()) {
                droits.evictAuthCache(null);
            } else {
                comptes.forEach(droits::evictAuthCache);
            }
        }
        flux.prevenir(sujet, comptes);
    }

    @PreDestroy
    void arreter() {
        arret = true;
        try {
            ecoute.destroy();
        } catch (Exception e) {
            log.debug("Arrêt de l'écoute temps réel : {}", e.getMessage());
        }
    }
}
