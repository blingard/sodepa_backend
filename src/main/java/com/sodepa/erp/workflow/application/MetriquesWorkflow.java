package com.sodepa.erp.workflow.application;

import com.sodepa.erp.workflow.infrastructure.entities.ActionWorkflowAudit;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowTacheRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mesures des circuits de validation, publiées avec les autres métriques
 * de l'application (Prometheus, OTLP).
 *
 * <ul>
 *   <li>{@code sodepa.workflow.actions} : actions des circuits (soumission,
 *       approbation, rejet, révision…), par circuit et par action ;</li>
 *   <li>{@code sodepa.workflow.decision.delai} : temps entre l'arrivée d'une
 *       tâche et sa décision ;</li>
 *   <li>{@code sodepa.workflow.operations.soumises} : opérations parties en
 *       validation au lieu de s'exécuter ;</li>
 *   <li>{@code sodepa.workflow.verrou.ecritures} : écritures faites hors
 *       circuit, par route et par objet : à zéro, le verrou peut bloquer ;</li>
 *   <li>{@code sodepa.workflow.taches.en_attente}, {@code .en_retard},
 *       {@code .attente_max} : état des boîtes de réception, par circuit.</li>
 * </ul>
 *
 * <p>Les compteurs passent par le registre global de Micrometer, que Spring
 * Boot alimente : un appelant n'a rien à injecter, et sans registre (tests
 * unitaires) la mesure est simplement perdue.</p>
 */
@Slf4j
@Component
public class MetriquesWorkflow {

    private static final String PREFIXE = "sodepa.workflow.";

    private final WorkflowTacheRepository taches;
    private final MultiGauge enAttente;
    private final MultiGauge enRetard;
    private final MultiGauge attenteMax;

    public MetriquesWorkflow(WorkflowTacheRepository taches, MeterRegistry registre) {
        this.taches = taches;
        this.enAttente = MultiGauge.builder(PREFIXE + "taches.en_attente")
                .description("Tâches en attente de décision").register(registre);
        this.enRetard = MultiGauge.builder(PREFIXE + "taches.en_retard")
                .description("Tâches en attente au-delà de leur échéance").register(registre);
        this.attenteMax = MultiGauge.builder(PREFIXE + "taches.attente_max")
                .description("Ancienneté de la plus vieille tâche en attente").baseUnit("seconds").register(registre);
    }

    /** Une action enregistrée dans la piste d'audit d'un circuit. */
    public static void action(String circuit, ActionWorkflowAudit action) {
        Counter.builder(PREFIXE + "actions")
                .description("Actions des circuits de validation")
                .tags("circuit", valeur(circuit), "action", action == null ? "inconnue" : action.name())
                .register(Metrics.globalRegistry).increment();
    }

    /** Décision d'une tâche, avec le temps passé depuis son arrivée. */
    public static void decision(String circuit, ActionWorkflowAudit action, Instant arrivee) {
        if (arrivee == null) {
            return;
        }
        Timer.builder(PREFIXE + "decision.delai")
                .description("Temps entre l'arrivée d'une tâche et sa décision")
                .tags("circuit", valeur(circuit), "action", action == null ? "inconnue" : action.name())
                .register(Metrics.globalRegistry)
                .record(Duration.between(arrivee, Instant.now()));
    }

    /** Opération partie en validation au lieu de s'exécuter. */
    public static void operationSoumise(String operation) {
        Counter.builder(PREFIXE + "operations.soumises")
                .description("Opérations soumises à un circuit")
                .tags("operation", valeur(operation))
                .register(Metrics.globalRegistry).increment();
    }

    /** Écriture faite hors circuit, relevée par le verrou. */
    public static void ecritureHorsCircuit(String route, String objet, String action, String mode) {
        Counter.builder(PREFIXE + "verrou.ecritures")
                .description("Écritures faites hors circuit")
                .tags(Tags.of("route", valeur(route), "objet", valeur(objet), "action", valeur(action), "mode", valeur(mode)))
                .register(Metrics.globalRegistry).increment();
    }

    /** Relevé des boîtes de réception : tâches en attente, en retard, et la plus ancienne, par circuit. */
    @Scheduled(fixedDelayString = "${sodepa.workflow.metriques.intervalle:PT1M}", initialDelayString = "PT30S")
    @Transactional(readOnly = true)
    public void relever() {
        try {
            Instant maintenant = Instant.now();
            Map<String, long[]> parCircuit = new HashMap<>();
            for (Object[] ligne : taches.statistiquesEnAttente(maintenant)) {
                String circuit = codeCircuit((String) ligne[0]);
                long[] cumul = parCircuit.computeIfAbsent(circuit, c -> new long[]{0, 0, 0});
                cumul[0] += ((Number) ligne[1]).longValue();
                cumul[1] += ligne[2] == null ? 0 : ((Number) ligne[2]).longValue();
                if (ligne[3] instanceof Instant plusAncienne) {
                    cumul[2] = Math.max(cumul[2], Duration.between(plusAncienne, maintenant).toSeconds());
                }
            }
            List<MultiGauge.Row<?>> attente = new ArrayList<>();
            List<MultiGauge.Row<?>> retard = new ArrayList<>();
            List<MultiGauge.Row<?>> anciennete = new ArrayList<>();
            parCircuit.forEach((circuit, c) -> {
                Tags tags = Tags.of("circuit", circuit);
                attente.add(MultiGauge.Row.of(tags, c[0]));
                retard.add(MultiGauge.Row.of(tags, c[1]));
                anciennete.add(MultiGauge.Row.of(tags, c[2]));
            });
            enAttente.register(attente, true);
            enRetard.register(retard, true);
            attenteMax.register(anciennete, true);
        } catch (RuntimeException e) {
            log.warn("[WORKFLOW] Relevé des tâches en attente impossible : {}", e.getMessage());
        }
    }

    /** Code d'un circuit sans sa marque de version archivée ({@code WF-X#v2-…}). */
    static String codeCircuit(String code) {
        if (code == null) {
            return "inconnu";
        }
        int marque = code.indexOf('#');
        return marque > 0 ? code.substring(0, marque) : code;
    }

    private static String valeur(String v) {
        return v == null || v.isBlank() ? "inconnu" : v;
    }
}
