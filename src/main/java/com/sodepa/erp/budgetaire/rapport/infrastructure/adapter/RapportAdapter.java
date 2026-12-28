package com.sodepa.erp.budgetaire.rapport.infrastructure.adapter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport;
import com.sodepa.erp.budgetaire.rapport.application.inputs.ExporterRapportInput;
import com.sodepa.erp.budgetaire.rapport.application.inputs.GenererRapportsInput;
import com.sodepa.erp.budgetaire.rapport.application.inputs.ListerRapportsInput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.GenerationRapportsOutput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportDetailOutput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportOutput;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.EtatRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.RapportEntity;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.repo.RapportRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Rapports budgétaires : liste, contenu, remise (US-BUD-404 à US-BUD-406).
 *
 * <p>
 * Un rapport suit les données jusqu'à sa remise, qui le fige : la Direction
 * Générale doit retrouver dans six mois ce qu'on lui a remis, même si une
 * opération de mars est enregistrée en mai.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RapportAdapter {

    /** À lui : la forme figée ne doit pas dépendre des réglages JSON des routes. */
    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule());

    private final RapportRepository rapportRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final RedactionRapport redaction;
    private final GenerationRapports generation;
    private final ExportRapport export;
    private final LignesDepense lignes;
    private final PerimetreBudgetaire perimetre;
    private final CircuitReferentielBudgetaire circuit;
    private final DestinatairesBudget destinataires;
    private final ApplicationEventPublisher evenements;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional(readOnly = true)
    public PageRecord<RapportOutput> listerRapports(ListerRapportsInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPORT_INFO);

        Perimetre portee = perimetre.courant();
        Page<RapportEntity> page = rapportRepository.rechercher(
                input.type() == null ? EnumSet.allOf(TypeRapport.class) : EnumSet.of(input.type()),
                input.annee() == null ? null : exercice(input.annee()).getId(), input.periode(), input.structureId(),
                portee.toutes(), portee.pourRequete(), CircuitReferentielBudgetaire.page(input.pageable(),
                        Sort.by(Sort.Order.desc("genereLe"), Sort.Order.asc("type"), Sort.Order.asc("id"))));
        Map<UUID, RapportOutput> fiches = fiches(page.getContent()).stream()
                .collect(Collectors.toMap(RapportOutput::id, Function.identity()));
        return CircuitReferentielBudgetaire.versPageRecord(page.map(r -> fiches.get(r.getId())));
    }

    @Transactional(readOnly = true)
    public RapportDetailOutput consulterRapport(UUID rapportId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPORT_INFO);
        return detail(accessible(rapportRepository.findById(rapportId)));
    }

    @Transactional(readOnly = true)
    public FichierExport exporterRapport(ExporterRapportInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RAPPORT_INFO);
        return export.produire(detail(accessible(rapportRepository.findById(input.rapportId()))), input.format());
    }

    /** Crée ceux qui manquent, sans attendre la tâche du matin ; une période en cours n'a pas de rapport. */
    @Transactional
    public GenerationRapportsOutput genererRapports(GenererRapportsInput input) {
        utilsService.hasPermission(Permissions.ETABLIR_BUDGET_RAPPORT);

        int maximum = input.type() != null && input.type().trimestriel() ? 4 : 12;
        if (input.type() == null || input.annee() == null || input.periode() == null || input.periode() < 1
                || input.periode() > maximum) {
            throw new RequeteInvalideException("PERIODE_OBLIGATOIRE", "Indiquez le rapport, l'année et la période.");
        }
        Perimetre portee = perimetre.courant();
        if (input.type() != TypeRapport.MENSUEL_UNITE && !portee.toutes()) {
            throw new AccesRefuseException("Le rapport de la SODEPA s'établit au Service du Budget.");
        }
        ExerciceBudgetaireEntity exercice = exercice(input.annee());
        if (exercice.getEtat() != EtatExercice.EXECUTOIRE && exercice.getEtat() != EtatExercice.CLOS) {
            throw new ConflitMetierException("BUDGET_NON_EXECUTOIRE",
                    "Le budget " + input.annee() + " n'est pas exécutoire : il n'a rien à rapporter.");
        }
        if (!LocalDate.now(horloge).isAfter(RedactionRapport.dernierMois(input.type(), input.annee(), input.periode())
                .atEndOfMonth())) {
            throw new ConflitMetierException("PERIODE_EN_COURS", "Le rapport de " + GenerationRapports.periode(
                    input.type(), input.annee(), input.periode()) + " s'établit une fois la période terminée.");
        }
        return new GenerationRapportsOutput(generation.generer(input.type(), exercice, input.periode(), portee,
                utilsService.getCurrentUserData().userId()));
    }

    /** Remet le rapport : une unité à la Direction Générale et au Service du Budget, la SODEPA au Directeur Général. */
    @Transactional
    public RapportDetailOutput remettreRapport(UUID rapportId) {
        utilsService.hasPermission(Permissions.ETABLIR_BUDGET_RAPPORT);

        RapportEntity r = accessible(rapportRepository.verrouiller(rapportId));
        if (r.getEtat() == EtatRapport.REMIS) {
            throw new ConflitMetierException("RAPPORT_REMIS", "Ce rapport est déjà remis.");
        }
        r.setContenu(ecrire(redaction.rediger(r)));
        r.setEtat(EtatRapport.REMIS);
        r.setRemisPar(utilsService.getCurrentUserData().userId());
        r.setRemisLe(horloge.instant());
        rapportRepository.saveAndFlush(r);

        RapportDetailOutput detail = detail(r);
        Set<UUID> comptes = destinataires.postes(DestinatairesBudget.POSTE_DG, DestinatairesBudget.POSTE_CHEF_BUDGET);
        comptes.removeAll(DestinatairesBudget.compte(r.getRemisPar()));
        if (!comptes.isEmpty()) {
            RapportOutput fiche = detail.rapport();
            evenements.publishEvent(new MessageBudget(comptes, "Rapport budgétaire remis", fiche.typeLibelle() + " de "
                    + fiche.periodeLibelle() + (fiche.structure() == null ? "" : ", " + fiche.structure()) + "."));
        }
        log.info("Rapport {} {} remis.", r.getType(), detail.rapport().periodeLibelle());
        return detail;
    }

    // ─── Lecture ────────────────────────────────────────────────────────────

    private RapportEntity accessible(Optional<RapportEntity> trouve) {
        RapportEntity r = trouve.orElseThrow(() -> new RessourceIntrouvableException("Ce rapport n'existe pas."));
        perimetre.exigerAcces(r.getStructureId(), "Ce rapport");
        return r;
    }

    private RapportDetailOutput detail(RapportEntity r) {
        return new RapportDetailOutput(fiches(List.of(r)).getFirst(),
                r.getEtat() == EtatRapport.REMIS ? lire(r.getContenu()) : redaction.rediger(r));
    }

    private List<RapportOutput> fiches(List<RapportEntity> rapports) {
        Map<UUID, Integer> annees = lignes.annees(rapports.stream().map(RapportEntity::getExerciceId)
                .collect(Collectors.toSet()));
        Map<UUID, String> structures = lignes.structures(rapports.stream().map(RapportEntity::getStructureId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        NomsActeurs noms = circuit.noms(rapports.stream().map(RapportEntity::getRemisPar));
        boolean etablit = utilsService.detientUnePermission(Permissions.ETABLIR_BUDGET_RAPPORT);
        LocalDate aujourdhui = LocalDate.now(horloge);
        return rapports.stream().map(r -> {
            int annee = annees.get(r.getExerciceId());
            boolean remis = r.getEtat() == EtatRapport.REMIS;
            return new RapportOutput(r.getId(), r.getType(), r.getType().libelle(), annee, r.getPeriode(),
                    GenerationRapports.periode(r.getType(), annee, r.getPeriode()), r.getStructureId(),
                    r.getStructureId() == null ? null : structures.get(r.getStructureId()), r.getEcheance(), r.getEtat(),
                    r.getGenereLe(), noms.de(r.getRemisPar()), r.getRemisLe(),
                    !remis && r.getEcheance() != null && aujourdhui.isAfter(r.getEcheance()), !remis && etablit);
        }).toList();
    }

    private ExerciceBudgetaireEntity exercice(Integer annee) {
        return exerciceRepository.findByAnnee(annee)
                .orElseThrow(() -> new RessourceIntrouvableException("L'exercice " + annee + " n'existe pas."));
    }

    private static String ecrire(ContenuRapport contenu) {
        try {
            return JSON.writeValueAsString(contenu);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Contenu de rapport non écrit", e);
        }
    }

    private static ContenuRapport lire(String contenu) {
        try {
            return JSON.readValue(contenu, ContenuRapport.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Contenu de rapport illisible", e);
        }
    }
}
