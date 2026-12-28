package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.ReallocationRepository;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Relance le comité de réallocation quand son délai d'avis est dépassé (US-BUD-304, H-26). */
@Component
@RequiredArgsConstructor
@Slf4j
public class RelanceComite {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ReallocationRepository reallocationRepository;
    private final SuiviReallocation suivi;
    private final DestinatairesBudget destinataires;
    private final Clock horloge;

    /**
     * Une seule relance par échéance, au président du comité et au DAF. Un
     * serveur arrêté ce matin-là ne perd rien : la demande est encore en retard
     * le lendemain.
     *
     * @return nombre de demandes relancées
     */
    @Scheduled(cron = "0 0 7 * * MON-FRI", zone = "Africa/Douala")
    @Transactional
    public int relancer() {
        List<ReallocationEntity> enRetard = reallocationRepository.aRelancer(EtatReallocation.AU_COMITE,
                LocalDate.now(horloge));
        for (ReallocationEntity r : enRetard) {
            String echeance = JOUR.format(r.getEcheanceAvis());
            r.setRelanceLe(horloge.instant());
            suivi.tracer(r, ActionReallocation.RELANCE_COMITE, null, "Avis attendu le " + echeance + ".");
            Set<UUID> comptes = new HashSet<>(destinataires.detenteurs(Permissions.DONNER_AVIS_BUDGET_REALLOCATION));
            comptes.addAll(destinataires.postes(DestinatairesBudget.POSTE_DAF));
            suivi.envoyer(r, comptes, "Avis du comité de réallocation en retard",
                    "L'avis était attendu le " + echeance + ".");
        }
        if (!enRetard.isEmpty()) {
            log.info("Comité de réallocation : {} demande(s) relancée(s).", enRetard.size());
        }
        return enRetard.size();
    }
}
