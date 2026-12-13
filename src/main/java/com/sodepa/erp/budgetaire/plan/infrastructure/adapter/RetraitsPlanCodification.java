package com.sodepa.erp.budgetaire.plan.infrastructure.adapter;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEntity;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Applique, le jour venu, les retraits qu'une version du plan de codification
 * a programmés à sa date d'effet (US-BUD-106, conception D4).
 *
 * <p>
 * Le retrait attend la date d'effet : un plan 2027 validé en décembre ne doit
 * pas retirer une tâche que le budget 2026 exécute encore. La tâche tourne
 * chaque nuit, et une fois au démarrage pour rattraper un serveur arrêté à
 * minuit. Elle est idempotente : rejouée, elle ne trouve plus rien.
 * </p>
 *
 * <p>
 * Elle ne consulte pas l'usage des éléments par les lignes : l'import a déjà
 * refusé tout retrait d'un élément budgété sur un exercice que le plan
 * gouverne, et les lignes des exercices antérieurs continuent de s'exécuter,
 * le journal des mouvements ne regardant pas l'état de l'élément.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RetraitsPlanCodification {

    private static final DateTimeFormatter DATE_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ElementProgrammatiqueRepository elementRepository;
    private final PlanVersionRepository versionRepository;
    private final Clock horloge;
    private final PlatformTransactionManager transactions;

    /** Chaque nuit, à 0 h 05 à Douala. */
    @Scheduled(cron = "0 5 0 * * *", zone = "Africa/Douala")
    public void chaqueNuit() {
        dansUneTransaction();
    }

    /** Rattrape les retraits échus pendant un arrêt ; une erreur ici n'empêche pas l'application de démarrer. */
    @EventListener(ApplicationReadyEvent.class)
    public void auDemarrage() {
        try {
            dansUneTransaction();
        } catch (RuntimeException e) {
            log.error("Retraits du plan de codification non appliqués au démarrage : {}", e.toString());
        }
    }

    /** Un appel interne ne passe pas par le proxy transactionnel : la transaction est ouverte ici. */
    private void dansUneTransaction() {
        new TransactionTemplate(transactions).executeWithoutResult(statut -> appliquerEchus());
    }

    /**
     * Désactive les éléments dont le retrait est échu à la date de l'horloge.
     *
     * @return nombre d'éléments retirés
     */
    @Transactional
    public int appliquerEchus() {
        LocalDate aujourdhui = LocalDate.now(horloge);
        List<ElementProgrammatiqueEntity> echus =
                elementRepository.findByActifTrueAndRetraitPrevuLeLessThanEqual(aujourdhui);
        if (echus.isEmpty()) {
            return 0;
        }
        Map<UUID, PlanVersionEntity> versions = versionRepository.findAllById(echus.stream()
                        .map(ElementProgrammatiqueEntity::getRetraitVersionId)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList())
                .stream()
                .collect(Collectors.toMap(PlanVersionEntity::getId, Function.identity()));
        Instant maintenant = horloge.instant();
        for (ElementProgrammatiqueEntity element : echus) {
            Optional<PlanVersionEntity> version = Optional.ofNullable(versions.get(element.getRetraitVersionId()));
            element.setActif(false);
            element.setMotifDesactivation("Retiré par le plan de codification n° "
                    + version.map(PlanVersionEntity::getReferenceSignature).orElse("?")
                    + ", en vigueur le " + DATE_FR.format(element.getRetraitPrevuLe()) + ".");
            // Le retrait a été décidé par le validateur de la version, pas par la tâche.
            element.setModifiePar(version.map(PlanVersionEntity::getValidePar).orElse("systeme"));
            element.setModifieLe(maintenant);
        }
        elementRepository.saveAll(echus);
        elementRepository.flush();
        log.info("Plan de codification : {} élément(s) retiré(s) au {}.", echus.size(), aujourdhui);
        return echus.size();
    }
}
