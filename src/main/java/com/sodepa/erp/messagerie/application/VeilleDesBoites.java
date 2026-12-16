package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.tempsreel.application.ConnexionTempsReel;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import jakarta.annotation.PreDestroy;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Folder;
import jakarta.mail.MessagingException;
import jakarta.mail.Store;
import jakarta.mail.event.MessageCountAdapter;
import jakarta.mail.event.MessageCountEvent;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.angus.mail.imap.IMAPFolder;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Prévient les écrans dès qu'un mail arrive, ou qu'un message est lu ailleurs.
 * <p>
 * Le serveur de mail le dit lui-même (IMAP IDLE, RFC 2177) : une connexion par
 * boîte, gardée seulement tant qu'une personne qui l'ouvre a l'ERP sous les
 * yeux. Une boîte partagée n'est veillée qu'une fois pour tous ses lecteurs.
 * </p>
 * <p>
 * Au-delà du plafond de boîtes veillées, ou si le serveur de mail refuse, les
 * écrans gardent leur relecture espacée : le compteur reste juste, moins vite.
 * </p>
 */
@Slf4j
@Component
public class VeilleDesBoites {

    private static final long REPRISE_MIN_MS = 5_000;
    private static final long REPRISE_MAX_MS = 300_000;

    private final ConnexionBoite connexion;
    private final MessagerieProperties proprietes;
    private final SignauxTempsReel signaux;

    /** Boîtes veillées ; l'accès est toujours gardé par {@code this}. */
    private final Map<UUID, Veille> veilles = new HashMap<>();
    /** Chercher les boîtes d'un compte lit la base : jamais dans le fil qui ouvre ou ferme un flux. */
    private final ExecutorService ouvertures = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("messagerie-veille").factory());

    public VeilleDesBoites(ConnexionBoite connexion, MessagerieProperties proprietes, SignauxTempsReel signaux) {
        this.connexion = connexion;
        this.proprietes = proprietes;
        this.signaux = signaux;
    }

    @EventListener
    public void surConnexion(ConnexionTempsReel evenement) {
        if ("aucun".equalsIgnoreCase(proprietes.getServeur())) {
            return;
        }
        ouvertures.execute(() -> {
            try {
                if (evenement.connecte()) {
                    arrivee(evenement.compteId());
                } else {
                    depart(evenement.compteId());
                }
            } catch (RuntimeException e) {
                log.warn("Veille des boîtes du compte {} : {}", evenement.compteId(), e.getMessage());
            }
        });
    }

    private void arrivee(UUID compte) {
        for (BoiteMessagerieEntity boite : connexion.boitesDe(compte)) {
            if (boite.getStatut() != BoiteMessagerieEntity.Statut.ACTIVE) {
                continue;
            }
            synchronized (this) {
                Veille veille = veilles.get(boite.getId());
                if (veille == null && veilles.size() >= proprietes.getBoitesVeilleesMax()) {
                    log.warn("Veille des boîtes : plafond de {} atteint, {} n'est pas veillée.",
                            proprietes.getBoitesVeilleesMax(), boite.getAdresse());
                    continue;
                }
                if (veille == null) {
                    veille = new Veille(boite);
                    veilles.put(boite.getId(), veille);
                    Thread.ofPlatform().daemon().name("messagerie-veille-" + boite.getId()).start(veille);
                }
                veille.lecteurs.add(compte);
            }
        }
    }

    private synchronized void depart(UUID compte) {
        veilles.values().removeIf(veille -> {
            if (veille.lecteurs.remove(compte) && veille.lecteurs.isEmpty()) {
                veille.arreter();
                return true;
            }
            return false;
        });
    }

    private void prevenir(Veille veille) {
        Set<UUID> lecteurs;
        synchronized (this) {
            lecteurs = Set.copyOf(veille.lecteurs);
        }
        lecteurs.forEach(lecteur -> signaux.prevenir(Sujet.MESSAGES, lecteur));
    }

    /** Une boîte gardée ouverte, en attente de ce que dit le serveur. */
    private final class Veille implements Runnable {

        private final BoiteMessagerieEntity boite;
        private final Set<UUID> lecteurs = new HashSet<>();
        private volatile boolean arret;
        private volatile Store ouvert;

        private Veille(BoiteMessagerieEntity boite) {
            this.boite = boite;
        }

        @Override
        public void run() {
            long reprise = REPRISE_MIN_MS;
            while (!arret) {
                long debut = System.currentTimeMillis();
                try (Store store = connexion.ouvrirPourVeille(boite)) {
                    ouvert = store;
                    attendre(store);
                } catch (AuthenticationFailedException | IllegalStateException e) {
                    // Mot de passe changé ou boîte fermée : insister bloquerait le compte sur le serveur.
                    log.warn("Veille de {} abandonnée : {}", boite.getAdresse(), e.getMessage());
                    abandonner();
                    return;
                } catch (MessagingException | RuntimeException e) {
                    if (!arret) {
                        log.debug("Veille de {} interrompue : {}", boite.getAdresse(), e.getMessage());
                    }
                } finally {
                    ouvert = null;
                }
                if (arret) {
                    return;
                }
                // Une veille qui a tenu repart vite ; un serveur qui refuse est rappelé de moins en moins souvent.
                reprise = System.currentTimeMillis() - debut > REPRISE_MAX_MS ? REPRISE_MIN_MS
                        : Math.min(REPRISE_MAX_MS, reprise * 2);
                if (!dormir(reprise)) {
                    return;
                }
                // Des messages ont pu arriver entre-temps.
                prevenir(this);
            }
        }

        private void attendre(Store store) throws MessagingException {
            IMAPFolder reception = (IMAPFolder) store.getFolder("INBOX");
            reception.open(Folder.READ_ONLY);
            reception.addMessageCountListener(new MessageCountAdapter() {
                @Override
                public void messagesAdded(MessageCountEvent e) {
                    prevenir(Veille.this);
                }

                @Override
                public void messagesRemoved(MessageCountEvent e) {
                    prevenir(Veille.this);
                }
            });
            reception.addMessageChangedListener(e -> prevenir(Veille.this));
            while (!arret && reception.isOpen()) {
                reception.idle();
            }
        }

        private void abandonner() {
            synchronized (VeilleDesBoites.this) {
                veilles.remove(boite.getId(), this);
            }
        }

        private boolean dormir(long ms) {
            synchronized (this) {
                if (!arret) {
                    try {
                        wait(ms);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
            }
            return !arret;
        }

        /** Fermer la connexion réveille le fil qui attend le serveur. */
        private void arreter() {
            synchronized (this) {
                arret = true;
                notifyAll();
            }
            Store store = ouvert;
            if (store != null) {
                Thread.ofPlatform().daemon().name("messagerie-veille-fin").start(() -> {
                    try {
                        store.close();
                    } catch (MessagingException e) {
                        log.debug("Fin de veille de {} : {}", boite.getAdresse(), e.getMessage());
                    }
                });
            }
        }
    }

    @PreDestroy
    synchronized void arreter() {
        ouvertures.shutdownNow();
        veilles.values().forEach(Veille::arreter);
        veilles.clear();
    }
}
