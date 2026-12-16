package com.sodepa.erp.tempsreel.application;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class SignauxTempsReelTest {

    private record Parti(Sujet sujet, Set<UUID> comptes) {
    }

    private final List<Parti> partis = new CopyOnWriteArrayList<>();
    private final SignauxTempsReel signaux = new SignauxTempsReel((sujet, comptes) -> partis.add(new Parti(sujet, comptes)));
    private final UUID awa = UUID.randomUUID();
    private final UUID paul = UUID.randomUUID();

    @AfterEach
    void arreter() {
        signaux.arreter();
    }

    @Test
    @DisplayName("les signaux rapprochés d'un même sujet n'en font qu'un")
    void regroupement() {
        signaux.prevenir(Sujet.NOTIFICATIONS, awa);
        signaux.prevenir(Sujet.NOTIFICATIONS, paul);
        signaux.prevenir(Sujet.NOTIFICATIONS, awa);
        signaux.prevenir(Sujet.NOTIFICATIONS, null);
        signaux.prevenir(Sujet.TACHES, awa);
        signaux.prevenirTous(Sujet.TACHES);

        attendre(2);
        assertThat(partis).containsExactlyInAnyOrder(
                new Parti(Sujet.NOTIFICATIONS, Set.of(awa, paul)), new Parti(Sujet.TACHES, Set.of()));
    }

    @Test
    @DisplayName("dans une transaction, le signal attend qu'elle soit validée ; annulée, il ne part pas")
    void apresLaValidation() throws InterruptedException {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        List<TransactionSynchronization> inscrits;
        try {
            signaux.prevenir(Sujet.DROITS, awa);
            inscrits = TransactionSynchronizationManager.getSynchronizations();
        } finally {
            TransactionSynchronizationManager.clear();
        }
        Thread.sleep(SignauxTempsReel.REGROUPEMENT_MS * 2);
        assertThat(partis).isEmpty();

        inscrits.forEach(TransactionSynchronization::afterCommit);
        attendre(1);
        assertThat(partis).containsExactly(new Parti(Sujet.DROITS, Set.of(awa)));
    }

    private void attendre(int nombre) {
        assertTimeoutPreemptively(java.time.Duration.ofSeconds(5), () -> {
            while (partis.size() < nombre) {
                Thread.sleep(20);
            }
        });
    }
}
