package com.sodepa.erp.tempsreel.application;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Les flux ouverts sur ce serveur, par compte.
 * <p>
 * Un flux s'arrête de lui-même à l'échéance du jeton qui l'a ouvert : l'écran
 * le rouvre avec un jeton frais. Un compte désactivé ou déconnecté ne le garde
 * donc pas. Un navigateur lent ne retient que son propre flux : chacun n'a
 * qu'un envoi en cours à la fois, les signaux suivants se confondent.
 * </p>
 */
@Slf4j
@Component
public class FluxOuverts implements SmartLifecycle {

    /** Au-delà, le plus ancien flux du compte se ferme : un navigateur n'en ouvre qu'un pour tous ses onglets. */
    static final int FLUX_PAR_COMPTE = 5;
    private static final int FILS_ENVOI = 8;

    private final Map<UUID, Deque<Flux>> parCompte = new ConcurrentHashMap<>();
    private final ApplicationEventPublisher evenements;
    private final ExecutorService envois;
    private volatile boolean enMarche = true;

    public FluxOuverts(ApplicationEventPublisher evenements) {
        this.evenements = evenements;
        ThreadPoolExecutor fils = new ThreadPoolExecutor(FILS_ENVOI, FILS_ENVOI, 30, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), Thread.ofPlatform().daemon().name("temps-reel-envoi-", 1).factory());
        fils.allowCoreThreadTimeOut(true);
        this.envois = fils;
    }

    /** Ouvre un flux pour ce compte, au plus pour cette durée. */
    public SseEmitter ouvrir(UUID compte, Duration duree) {
        SseEmitter canal = new SseEmitter(Math.max(1000, duree.toMillis()));
        Flux flux = new Flux(compte, canal);
        canal.onCompletion(() -> retirer(flux));
        canal.onTimeout(canal::complete);
        canal.onError(e -> retirer(flux));
        Flux enTrop = null;
        boolean premier;
        synchronized (this) {
            Deque<Flux> siens = parCompte.computeIfAbsent(compte, c -> new ArrayDeque<>());
            premier = siens.isEmpty();
            siens.addLast(flux);
            if (siens.size() > FLUX_PAR_COMPTE) {
                enTrop = siens.pollFirst();
            }
        }
        if (enTrop != null) {
            enTrop.canal.complete();
        }
        if (premier) {
            evenements.publishEvent(new ConnexionTempsReel(compte, true));
        }
        // Un premier envoi ouvre la réponse tout de suite : sans lui, l'écran attendrait le premier signal.
        flux.prevenir(null);
        return canal;
    }

    /** Prévient les flux de ces comptes ; vide : tous. */
    public void prevenir(Sujet sujet, Set<UUID> comptes) {
        for (Flux flux : copie(comptes)) {
            flux.prevenir(sujet);
        }
    }

    /** Comptes qui suivent le temps réel sur ce serveur. */
    public Set<UUID> comptesConnectes() {
        return Set.copyOf(parCompte.keySet());
    }

    /** Garde la connexion ouverte à travers les relais, et repère les navigateurs partis. */
    @Scheduled(fixedDelayString = "${sodepa.temps-reel.battement-ms:25000}")
    public void battre() {
        copie(Set.of()).forEach(f -> f.prevenir(null));
    }

    private synchronized List<Flux> copie(Set<UUID> comptes) {
        Collection<Deque<Flux>> choisis = comptes.isEmpty() ? parCompte.values()
                : comptes.stream().map(parCompte::get).filter(java.util.Objects::nonNull).toList();
        return choisis.stream().flatMap(Deque::stream).toList();
    }

    private void retirer(Flux flux) {
        boolean dernier;
        synchronized (this) {
            Deque<Flux> siens = parCompte.get(flux.compte);
            if (siens == null || !siens.remove(flux)) {
                return;
            }
            dernier = siens.isEmpty();
            if (dernier) {
                parCompte.remove(flux.compte);
            }
        }
        if (dernier) {
            evenements.publishEvent(new ConnexionTempsReel(flux.compte, false));
        }
    }

    private final class Flux {
        private final UUID compte;
        private final SseEmitter canal;
        private final Set<Sujet> enAttente = EnumSet.noneOf(Sujet.class);
        private boolean battement;
        private boolean enCours;

        private Flux(UUID compte, SseEmitter canal) {
            this.compte = compte;
            this.canal = canal;
        }

        /** @param sujet {@code null} pour un simple battement */
        private void prevenir(Sujet sujet) {
            synchronized (enAttente) {
                if (sujet == null) {
                    battement = true;
                } else {
                    enAttente.add(sujet);
                }
                if (enCours) {
                    return;
                }
                enCours = true;
            }
            try {
                envois.execute(this::envoyer);
            } catch (RejectedExecutionException arret) {
                retirer(this);
            }
        }

        private void envoyer() {
            while (true) {
                List<Sujet> sujets;
                synchronized (enAttente) {
                    if (enAttente.isEmpty() && !battement) {
                        enCours = false;
                        return;
                    }
                    sujets = List.copyOf(enAttente);
                    enAttente.clear();
                    battement = false;
                }
                try {
                    if (sujets.isEmpty()) {
                        canal.send(SseEmitter.event().comment("ok"));
                    }
                    for (Sujet sujet : sujets) {
                        canal.send(SseEmitter.event().name("signal").data(sujet.name()));
                    }
                } catch (IOException | IllegalStateException parti) {
                    // Navigateur fermé ou flux échu : le serveur web termine la requête de son côté.
                    retirer(this);
                    return;
                }
            }
        }
    }

    // ---- Arrêt du serveur : fermer les flux avant d'attendre la fin des requêtes ------------------------------

    @Override
    public void start() {
        enMarche = true;
    }

    @Override
    public void stop() {
        enMarche = false;
        copie(Set.of()).forEach(f -> f.canal.complete());
        envois.shutdown();
    }

    @Override
    public boolean isRunning() {
        return enMarche;
    }
}
