package com.sodepa.erp.budgetaire.campagne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.application.RetardatairesEtape;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.CampagneEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.EtapeCampagneEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.CampagneRepository;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.EtapeCampagneRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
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
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Relance les responsables des étapes en retard, et la DPD (US-BUD-502). */
@Component
@RequiredArgsConstructor
@Slf4j
public class RelanceCampagne {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Une étape toujours en retard se rappelle chaque semaine. */
    private static final int JOURS_ENTRE_RELANCES = 7;

    private final CampagneRepository campagneRepository;
    private final EtapeCampagneRepository etapeRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final DestinatairesCampagne destinataires;
    private final List<RetardatairesEtape> suivis;
    private final Clock horloge;

    /**
     * Un serveur arrêté ce matin-là ne perd rien : l'étape est encore en retard
     * le lendemain.
     *
     * @return nombre d'étapes relancées
     */
    @Scheduled(cron = "0 15 7 * * MON-FRI", zone = "Africa/Douala")
    @Transactional
    public int relancer() {
        LocalDate aujourdhui = LocalDate.now(horloge);
        int relancees = 0;
        for (CampagneEntity c : campagneRepository.aSuivre()) {
            int annee = exerciceRepository.findById(c.getExerciceId()).orElseThrow().getAnnee();
            for (EtapeCampagneEntity e : etapeRepository.findByCampagneIdOrderByNumero(c.getId())) {
                boolean aRelancer = e.getFaiteLe() == null && aujourdhui.isAfter(e.getEcheance())
                        && (e.getRelanceeLe() == null
                        || !aujourdhui.isBefore(e.getRelanceeLe().plusDays(JOURS_ENTRE_RELANCES)));
                if (aRelancer) {
                    relancer(c.getExerciceId(), annee, e);
                    e.setRelanceeLe(aujourdhui);
                    relancees++;
                }
            }
        }
        if (relancees > 0) {
            log.info("Campagne budgétaire : {} étape(s) en retard relancée(s).", relancees);
        }
        return relancees;
    }

    private void relancer(UUID exerciceId, int annee, EtapeCampagneEntity e) {
        Set<UUID> comptes = new HashSet<>(suivis.stream()
                .map(s -> s.retardataires(exerciceId, e.etape())).flatMap(Optional::stream).findFirst()
                .orElseGet(() -> destinataires.comptes(e.etape().acteur(), exerciceId)));
        comptes.addAll(destinataires.comptes(ActeurCampagne.DPD, exerciceId));
        destinataires.prevenir(comptes, null, "Budget " + annee + " : étape en retard",
                "L'étape " + e.getNumero() + ", « " + e.etape().libelle() + " », était attendue le "
                        + JOUR.format(e.getEcheance()) + ". Livrable : " + e.etape().livrable().toLowerCase(Locale.ROOT)
                        + ".");
    }
}
