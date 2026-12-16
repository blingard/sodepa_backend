package com.sodepa.erp.tempsreel.application;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Prévient les écrans ouverts que quelque chose a changé.
 * <p>
 * Un signal ne porte aucune donnée métier : l'écran relit ce qui le concerne
 * par l'API habituelle, sous ses droits. Il part après la validation de la
 * transaction, sinon l'écran relirait l'état d'avant. Les signaux d'un même
 * quart de seconde se confondent, et partent d'un fil à part : un Redis lent
 * ou absent ne retarde jamais une opération métier.
 * </p>
 */
@Slf4j
@Component
public class SignauxTempsReel {

    static final long REGROUPEMENT_MS = 250;

    /** Envoie des signaux à tous les serveurs de l'application, celui-ci compris. */
    public interface Diffusion {
        /** @param comptes comptes à prévenir ; vide : tous ceux qui sont connectés */
        void diffuser(Sujet sujet, Set<UUID> comptes);
    }

    /** Comptes à prévenir d'un sujet. */
    private static final class Attente {
        private final Set<UUID> comptes = new HashSet<>();
        private boolean tous;
    }

    private final Diffusion diffusion;
    private final ScheduledExecutorService fil;
    private final Map<Sujet, Attente> enAttente = new EnumMap<>(Sujet.class);
    private boolean programme;

    @Autowired
    public SignauxTempsReel(Diffusion diffusion) {
        this(diffusion, Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().daemon().name("temps-reel-signaux").factory()));
    }

    SignauxTempsReel(Diffusion diffusion, ScheduledExecutorService fil) {
        this.diffusion = diffusion;
        this.fil = fil;
    }

    /** Prévient un compte, une fois la transaction en cours validée. */
    public void prevenir(Sujet sujet, UUID compte) {
        if (compte != null) {
            apresValidation(() -> noter(sujet, compte));
        }
    }

    /** Prévient tous les comptes connectés, une fois la transaction en cours validée. */
    public void prevenirTous(Sujet sujet) {
        apresValidation(() -> noter(sujet, null));
    }

    private static void apresValidation(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private synchronized void noter(Sujet sujet, UUID compte) {
        Attente attente = enAttente.computeIfAbsent(sujet, s -> new Attente());
        if (compte == null) {
            attente.tous = true;
        } else {
            attente.comptes.add(compte);
        }
        if (!programme) {
            try {
                fil.schedule(this::partir, REGROUPEMENT_MS, TimeUnit.MILLISECONDS);
                programme = true;
            } catch (RejectedExecutionException arret) {
                enAttente.clear();
            }
        }
    }

    private void partir() {
        Map<Sujet, Attente> lot;
        synchronized (this) {
            lot = new EnumMap<>(enAttente);
            enAttente.clear();
            programme = false;
        }
        lot.forEach((sujet, attente) -> {
            try {
                diffusion.diffuser(sujet, attente.tous ? Set.of() : Set.copyOf(attente.comptes));
            } catch (RuntimeException e) {
                log.warn("Signal {} non diffusé : {}", sujet, e.getMessage());
            }
        });
    }

    @PreDestroy
    void arreter() {
        fil.shutdownNow();
    }
}
