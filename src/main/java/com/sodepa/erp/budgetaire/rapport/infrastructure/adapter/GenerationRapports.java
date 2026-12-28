package com.sodepa.erp.budgetaire.rapport.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.Periodes;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.EtatRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.RapportEntity;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.repo.RapportRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Prépare les rapports d'une période terminée, prévient ceux qui les
 * remettent, et les rappelle la veille de l'échéance (US-BUD-404, US-BUD-405,
 * H-21).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class GenerationRapports {

    private static final String SYSTEME = "SYSTEME";
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Set<EtatExercice> EXECUTES = EnumSet.of(EtatExercice.EXECUTOIRE, EtatExercice.CLOS);

    private final RapportRepository rapportRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final StructureBudgetaireRepository structureRepository;
    private final RedactionRapport redaction;
    private final LignesDepense lignes;
    private final ParametresEnVigueur parametres;
    private final DestinatairesBudget destinataires;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    /**
     * Chaque matin, et pas seulement le 1er : un serveur arrêté ce jour-là
     * génère les rapports le lendemain. Un rapport déjà créé ne l'est pas deux fois.
     */
    @Scheduled(cron = "0 0 6 * * *", zone = "Africa/Douala")
    @Transactional
    public int genererLaPeriodeEcoulee() {
        YearMonth ecoule = YearMonth.now(horloge).minusMonths(1);
        Optional<ExerciceBudgetaireEntity> exercice = exerciceRepository.findByAnnee(ecoule.getYear())
                .filter(e -> EXECUTES.contains(e.getEtat()));
        if (exercice.isEmpty()) {
            return 0;
        }
        int mois = ecoule.getMonthValue();
        int crees = generer(TypeRapport.MENSUEL_UNITE, exercice.get(), mois, Perimetre.GLOBAL, SYSTEME)
                + generer(TypeRapport.MENSUEL_SODEPA, exercice.get(), mois, Perimetre.GLOBAL, SYSTEME)
                + (mois % 3 == 0 ? generer(TypeRapport.TRIMESTRIEL, exercice.get(), mois / 3, Perimetre.GLOBAL, SYSTEME) : 0);
        if (crees > 0) {
            log.info("Rapports budgétaires de {} : {} généré(s).", Periodes.libelle(ecoule), crees);
        }
        return crees;
    }

    /** Crée les rapports absents de la période, dans le périmètre donné. */
    int generer(TypeRapport type, ExerciceBudgetaireEntity exercice, int periode, Perimetre portee, String auteur) {
        Set<UUID> existants = rapportRepository.findByTypeAndExerciceIdAndPeriode(type, exercice.getId(), periode)
                .stream().map(RapportEntity::getStructureId).collect(Collectors.toCollection(HashSet::new));
        // Un ensemble qui accepte le nul : c'est la structure d'un rapport de toute la SODEPA.
        List<UUID> structures = type == TypeRapport.MENSUEL_UNITE
                ? rapportRepository.structuresBudgetees(exercice.getId()).stream().filter(portee::couvre).toList()
                : Collections.singletonList(null);
        LocalDate echeance = echeance(type, exercice.getAnnee(), periode);
        String nom = periode(type, exercice.getAnnee(), periode);
        int crees = 0;
        for (UUID structureId : structures) {
            if (existants.contains(structureId)) {
                continue;
            }
            rapportRepository.saveAndFlush(RapportEntity.builder().id(UUID.randomUUID()).type(type)
                    .exerciceId(exercice.getId()).periode(periode).structureId(structureId).echeance(echeance)
                    .etat(EtatRapport.GENERE).generePar(auteur).genereLe(horloge.instant()).build());
            crees++;
            if (structureId != null) {
                StructureBudgetaireEntity structure = lignes.structure(structureId);
                Set<UUID> comptes = new HashSet<>(destinataires.ordonnateur(structure));
                comptes.addAll(destinataires.serviceEngagement(structure));
                prevenir(comptes, "Rapport budgétaire de " + nom, "Le rapport de " + intitule(structureId)
                        + " est prêt. Expliquez ses écarts et remettez-le au plus tard le " + JOUR.format(echeance) + ".");
            }
        }
        if (crees > 0) {
            prevenir(destinataires.postes(DestinatairesBudget.POSTE_CHEF_BUDGET), type.libelle() + " — " + nom,
                    (structures.getFirst() == null ? "Le rapport est prêt" : crees + " rapport(s) d'unité sont prêts")
                            + (echeance == null ? "." : ", à remettre au plus tard le " + JOUR.format(echeance) + "."));
        }
        return crees;
    }

    /**
     * Un seul rappel par rapport, la veille de son échéance.
     *
     * @return nombre de rapports rappelés
     */
    @Scheduled(cron = "0 0 7 * * *", zone = "Africa/Douala")
    @Transactional
    public int rappeler() {
        List<RapportEntity> aRappeler = rapportRepository.aRappeler(LocalDate.now(horloge).plusDays(1));
        for (RapportEntity r : aRappeler) {
            r.setRappelLe(horloge.instant());
            int annee = exerciceRepository.findById(r.getExerciceId()).orElseThrow().getAnnee();
            String titre = "Rapport budgétaire de " + periode(r.getType(), annee, r.getPeriode()) + " à remettre";
            String echeance = " Échéance : le " + JOUR.format(r.getEcheance()) + ".";
            if (r.getStructureId() == null) {
                prevenir(destinataires.postes(DestinatairesBudget.POSTE_CHEF_BUDGET), titre,
                        "Le rapport de la SODEPA n'est pas remis." + echeance);
                continue;
            }
            StructureBudgetaireEntity structure = structureRepository.findById(r.getStructureId()).orElseThrow();
            int sansExplication = redaction.rediger(r).ecartsSansExplication();
            if (sansExplication > 0) {
                prevenir(destinataires.serviceEngagement(structure), titre, sansExplication
                        + " écart(s) de " + intitule(r.getStructureId()) + " n'ont pas d'explication." + echeance);
            } else {
                prevenir(destinataires.ordonnateur(structure), titre, "Le rapport de " + intitule(r.getStructureId())
                        + " n'est pas remis." + echeance);
            }
        }
        return aRappeler.size();
    }

    /** Le 5 du mois suivant pour une unité, le 10 pour la SODEPA ; la procédure n'en fixe pas au trimestre. */
    private LocalDate echeance(TypeRapport type, int annee, int periode) {
        if (type.trimestriel()) {
            return null;
        }
        YearMonth suivant = YearMonth.of(annee, periode).plusMonths(1);
        int jour = parametres.valeur(type == TypeRapport.MENSUEL_UNITE ? CodeParametre.RAPPORT_MENSUEL_UNITES_JOUR
                : CodeParametre.RAPPORT_MENSUEL_SODEPA_JOUR, suivant.atDay(1)).intValue();
        return suivant.atDay(Math.min(jour, suivant.lengthOfMonth()));
    }

    static String periode(TypeRapport type, int annee, int periode) {
        return type.trimestriel() ? Periodes.trimestre(annee, periode) : Periodes.libelle(YearMonth.of(annee, periode));
    }

    private String intitule(UUID structureId) {
        return lignes.structures(Set.of(structureId)).get(structureId);
    }

    private void prevenir(Set<UUID> comptes, String titre, String message) {
        if (!comptes.isEmpty()) {
            evenements.publishEvent(new MessageBudget(comptes, titre, message));
        }
    }
}
