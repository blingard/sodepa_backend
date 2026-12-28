package com.sodepa.erp.budgetaire.source.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.ProjectionDemande;
import com.sodepa.erp.budgetaire.commun.UsageReferentiels;
import com.sodepa.erp.budgetaire.source.application.inputs.CreerSourceInput;
import com.sodepa.erp.budgetaire.source.application.inputs.ListerSourcesInput;
import com.sodepa.erp.budgetaire.source.application.inputs.ModifierSourceInput;
import com.sodepa.erp.budgetaire.source.application.outputs.SourceFinancementOutput;
import com.sodepa.erp.budgetaire.source.infrastructure.adapter.regles.RegleCreationSource;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import com.sodepa.erp.budgetaire.source.infrastructure.event.DemandeSourceEvent;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Règles des sources de financement (US-BUD-108).
 *
 * <p>
 * Aucune source n'est semée d'office, pas même « Ressources propres » : le
 * chef du budget la crée sous maker-checker, comme les autres, pour que son
 * auteur et son validateur soient connus. Le circuit maker-checker est porté
 * par {@link CircuitReferentielBudgetaire}.
 * </p>
 *
 * <p>
 * Le code d'une source ({@code SF-AAAA-NNNN}) est attribué à sa création
 * réelle, d'une séquence : une demande rejetée ne consomme aucun numéro.
 * L'identifiant est tiré à la soumission ; une source de même libellé est un
 * doublon probable ({@link RegleCreationSource}).
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SourceFinancementAdapter {

    private static final MakerCheckerEntityName TYPE = MakerCheckerEntityName.BUDGET_SOURCE_FINANCEMENT;

    private final SourceFinancementRepository sourceRepository;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final UsageReferentiels usageReferentiels;
    private final Clock horloge;
    private final ControleCreation controleCreation;
    private final RegleCreationSource regle;
    private final GenerateurDeCodes codes;

    /** Préfixe et séquence des codes de source. */
    static final String PREFIXE_CODE = "SF";
    static final String SEQUENCE_CODE = "seq_code_source_financement";

    // ─── Demandes ───────────────────────────────────────────────────────────

    /**
     * Soumet la création d'une source.
     *
     * @throws com.sodepa.erp.share.doublons.CreationContesteeException libellé, type ou bailleur refusés
     *         (400, sous leur champ), ou source de même libellé sans motif qui maintienne la création (409)
     */
    @Transactional
    public SubmissionOutput initCreer(CreerSourceInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_BUDGET_SOURCE_FINANCEMENT);

        SignalementDoublon doublon = controleCreation.exiger(regle, input, input.motifDoublon());
        DemandeSourceEvent demande = demandeDeCreation(input);
        return soumettre(UUID.randomUUID(), demande.libelle(), demande, doublon);
    }

    /** Contrôle une création sans rien écrire : refus champ par champ, source de même libellé. */
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreation(CreerSourceInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_BUDGET_SOURCE_FINANCEMENT);
        return controleCreation.verifier(regle, input);
    }

    /**
     * Règles d'une création, chacune sous son champ : libellé, type, bailleur
     * d'un partenaire. Le doublon relève de la clé de {@link RegleCreationSource}.
     * N'écrit rien.
     */
    public void controlerCreation(CreerSourceInput input, Constats constats) {
        constats.verifier("libelle", () -> obligatoire(input.libelle(), "LIBELLE_OBLIGATOIRE", "Indiquez le libellé."));
        if (input.type() == null) {
            constats.refuser("type", "TYPE_OBLIGATOIRE", "Indiquez le type de la source de financement.");
        } else {
            constats.verifier("bailleur", () -> bailleurValide(input.type(), input.bailleur()));
        }
    }

    /** La création normalisée ; le code attend la création réelle. */
    private static DemandeSourceEvent demandeDeCreation(CreerSourceInput input) {
        return DemandeSourceEvent.creation(null,
                obligatoire(input.libelle(), "LIBELLE_OBLIGATOIRE", "Indiquez le libellé."), input.type(),
                bailleurValide(input.type(), input.bailleur()));
    }

    /**
     * Crée une source au terme d'un circuit de validation, par la même méthode
     * qu'une demande acceptée.
     *
     * @param makerId   compte qui a saisi la source
     * @param checkerId compte qui a approuvé le circuit en dernier
     */
    @Transactional
    public UUID creerDepuisCircuit(CreerSourceInput input, UUID makerId, UUID checkerId) {
        DemandeSourceEvent demande = demandeDeCreation(input);
        UUID sourceId = UUID.randomUUID();
        creer(circuit.demandeDeCircuit(MakerCheckerEntityName.BUDGET_SOURCE_FINANCEMENT, sourceId, makerId),
                demande, sourceId, String.valueOf(checkerId));
        return sourceId;
    }

    /** Soumet le changement de libellé ou de bailleur. */
    @Transactional
    public SubmissionOutput initModifier(ModifierSourceInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_SOURCE_FINANCEMENT);

        SourceFinancementEntity source = trouver(input.id());
        exigerActive(source);
        String libelle = obligatoire(input.libelle(), "LIBELLE_OBLIGATOIRE", "Indiquez le libellé.");
        String bailleur = bailleurValide(source.getType(), input.bailleur());
        if (libelle.equals(source.getLibelle()) && Objects.equals(bailleur, source.getBailleur())) {
            throw new RequeteInvalideException("AUCUNE_MODIFICATION",
                    "La demande ne change rien à la source " + source.getCode() + ".");
        }
        refuserSiDemandeEnAttente(source.getId(), source.getCode());
        return soumettre(source.getId(), source.getCode(), DemandeSourceEvent.modification(libelle, bailleur),
                DemandeSourceEvent.modification(source.getLibelle(), source.getBailleur()).versCharge());
    }

    /** Soumet la désactivation d'une source ; le motif est obligatoire. */
    @Transactional
    public SubmissionOutput initDesactiver(ChangerEtatInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_SOURCE_FINANCEMENT);

        String motif = facultatif(input.motif());
        if (motif == null) {
            throw new RequeteInvalideException("MOTIF_OBLIGATOIRE", "Indiquez le motif de la désactivation.");
        }
        SourceFinancementEntity source = trouver(input.id());
        exigerActive(source);
        controlerDesactivable(source);
        refuserSiDemandeEnAttente(source.getId(), source.getCode());
        return soumettre(source.getId(), source.getCode(),
                DemandeSourceEvent.changementEtat(OperationReferentiel.DESACTIVER, motif), Map.of("actif", true));
    }

    /** Soumet la réactivation d'une source désactivée. */
    @Transactional
    public SubmissionOutput initReactiver(ChangerEtatInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_SOURCE_FINANCEMENT);

        SourceFinancementEntity source = trouver(input.id());
        exigerInactive(source);
        refuserSiDemandeEnAttente(source.getId(), source.getCode());
        return soumettre(source.getId(), source.getCode(),
                DemandeSourceEvent.changementEtat(OperationReferentiel.REACTIVER, facultatif(input.motif())),
                Map.of("actif", false));
    }

    /** Tranche une demande portant sur une source. */
    @Transactional
    public void decider(DeciderDemandeInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT);

        CircuitReferentielBudgetaire.DecisionOuverte decision = circuit.ouvrirDecision(
                TYPE, input.requestId(), input.decision(), input.notes(),
                "Aucune demande sur une source de financement ne porte cet identifiant.");
        if (decision.acceptee()) {
            appliquer(decision.demande(), decision.validateur());
        }
        circuit.cloturer(decision, input.notes());
    }

    // ─── Lectures ───────────────────────────────────────────────────────────

    /** Sources triées par code, filtrées par type. */
    @Transactional(readOnly = true)
    public PageRecord<SourceFinancementOutput> lister(ListerSourcesInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_SOURCE_FINANCEMENT_INFO);

        Page<SourceFinancementEntity> sources = sourceRepository.rechercher(input.type(), input.inclureInactives(),
                CircuitReferentielBudgetaire.page(input.pageable(), Sort.by("code")));
        NomsActeurs noms = circuit.noms(sources.stream().flatMap(SourceFinancementAdapter::acteurs));
        return CircuitReferentielBudgetaire.versPageRecord(sources.map(s -> SourceFinancementOutput.depuis(s, noms)));
    }

    /** Fiche d'une source. */
    @Transactional(readOnly = true)
    public SourceFinancementOutput consulter(UUID id) {
        utilsService.hasPermission(Permissions.GET_BUDGET_SOURCE_FINANCEMENT_INFO);
        SourceFinancementEntity source = trouver(id);
        return SourceFinancementOutput.depuis(source, circuit.noms(acteurs(source)));
    }

    private static Stream<String> acteurs(SourceFinancementEntity s) {
        return Stream.of(s.getCreePar(), s.getValidePar(), s.getModifiePar()).filter(Objects::nonNull);
    }

    /** Demandes en attente que l'appelant peut trancher (les siennes exclues), avec leur contenu. */
    @Transactional(readOnly = true)
    public PageRecord<DemandeBudgetaireOutput<SourceFinancementOutput>> demandesEnAttente(Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT);
        return circuit.demandesEnAttente(TYPE, pageable, this::projeter);
    }

    /**
     * La source telle que la demande la laisserait, et telle qu'elle est.
     * Aucune règle n'est rejouée : elles le seront à la validation.
     */
    private ProjectionDemande<SourceFinancementOutput> projeter(MakerCheckerRequestEntity demande) {
        DemandeSourceEvent charge = DemandeSourceEvent.depuisCharge(demande.getPayload());
        UUID sourceId = UUID.fromString(demande.getEntityPk());
        if (charge.operation() == OperationReferentiel.CREER) {
            return ProjectionDemande.creation(
                    SourceFinancementOutput.depuis(nouvelleSource(demande, charge, sourceId), NomsActeurs.AUCUN));
        }
        SourceFinancementEntity source = trouver(sourceId);
        SourceFinancementEntity projetee = source.toBuilder().build();
        reporter(projetee, charge);
        return new ProjectionDemande<>(charge.operation(), charge.motif(), 
                SourceFinancementOutput.depuis(projetee, NomsActeurs.AUCUN),
                SourceFinancementOutput.depuis(source, NomsActeurs.AUCUN));
    }

    // ─── Application d'une demande validée ──────────────────────────────────

    private void appliquer(MakerCheckerRequestEntity demande, String validateur) {
        DemandeSourceEvent charge = DemandeSourceEvent.depuisCharge(demande.getPayload());
        UUID sourceId = UUID.fromString(demande.getEntityPk());
        if (charge.operation() == OperationReferentiel.CREER) {
            creer(demande, charge, sourceId, validateur);
            return;
        }

        SourceFinancementEntity source = trouver(sourceId);
        switch (charge.operation()) {
            case MODIFIER -> {
                exigerActive(source);
                bailleurValide(source.getType(), charge.bailleur());
            }
            case DESACTIVER -> {
                exigerActive(source);
                controlerDesactivable(source);
            }
            case REACTIVER -> exigerInactive(source);
            default -> throw new IllegalStateException("Opération déjà traitée : " + charge.operation());
        }
        reporter(source, charge);
        source.setModifiePar(demande.getMakerId());
        source.setModifieLe(horloge.instant());
        try {
            sourceRepository.saveAndFlush(source);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new ConflitMetierException("SOURCE_MODIFIEE_ENTRE_TEMPS",
                    "La source " + source.getCode() + " vient d'être modifiée : rechargez-la avant de décider.");
        }
        log.info("Sources de financement : {} de {} appliquée (demande {}).",
                charge.operation(), source.getCode(), demande.getId());
    }

    private void creer(MakerCheckerRequestEntity demande, DemandeSourceEvent charge, UUID sourceId, String validateur) {
        controleCreation.exigerALaCreation(regle,
                new CreerSourceInput(charge.libelle(), charge.type(), charge.bailleur(), null));
        // Une demande soumise avant l'attribution des codes porte encore le sien.
        String code = charge.code() != null ? charge.code() : nouveauCode();
        SourceFinancementEntity source = nouvelleSource(demande, charge, sourceId);
        source.setCode(code);
        source.setValidePar(validateur);
        source.setValideLe(horloge.instant());
        try {
            sourceRepository.saveAndFlush(source);
        } catch (DataIntegrityViolationException e) {
            throw codeExistant(code);
        }
        log.info("Sources de financement : {} créée (demande {}).", code, demande.getId());
    }

    /**
     * Code {@code SF-AAAA-NNNN} de la séquence, l'année étant celle de la
     * création ; un code déjà pris (saisi avant la génération) est sauté.
     */
    private String nouveauCode() {
        for (int essai = 0; essai < 1000; essai++) {
            String code = codes.attribuer(PREFIXE_CODE, SEQUENCE_CODE, sourceRepository::count,
                    LocalDate.now(horloge), 4);
            if (!sourceRepository.existsByCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Aucun code de source libre : la séquence " + SEQUENCE_CODE + " est à recaler.");
    }

    /** La source que crée la demande, avant validation ; sert aussi à l'aperçu du valideur. */
    private static SourceFinancementEntity nouvelleSource(MakerCheckerRequestEntity demande, DemandeSourceEvent charge,
                                                          UUID sourceId) {
        return SourceFinancementEntity.builder()
                .id(sourceId)
                .code(charge.code())
                .libelle(charge.libelle())
                .type(charge.type())
                .bailleur(facultatif(charge.bailleur()))
                .actif(true)
                .demandeCreationId(demande.getId())
                .creePar(demande.getMakerId())
                .creeLe(demande.getCreatedAt())
                .build();
    }

    /**
     * Reporte sur la source ce que change une demande autre qu'une création.
     * Partagé par l'application et l'aperçu : le valideur voit exactement ce
     * qui sera écrit.
     */
    private static void reporter(SourceFinancementEntity source, DemandeSourceEvent charge) {
        switch (charge.operation()) {
            case MODIFIER -> {
                source.setLibelle(charge.libelle());
                source.setBailleur(facultatif(charge.bailleur()));
            }
            case DESACTIVER -> {
                source.setActif(false);
                source.setMotifDesactivation(charge.motif());
            }
            case REACTIVER -> {
                source.setActif(true);
                source.setMotifDesactivation(null);
            }
            default -> throw new IllegalStateException("Opération sans report : " + charge.operation());
        }
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    /** Un partenaire se nomme : c'est ce qui permet de suivre ce qu'il finance (H-30). */
    private static String bailleurValide(TypeSourceFinancement type, String bailleur) {
        String valeur = facultatif(bailleur);
        if (type == TypeSourceFinancement.PARTENAIRE && valeur == null) {
            throw new RequeteInvalideException("BAILLEUR_OBLIGATOIRE",
                    "Nommez le partenaire ou le bailleur de cette source de financement.");
        }
        return valeur;
    }

    private void controlerDesactivable(SourceFinancementEntity source) {
        if (usageReferentiels.sourceUtilisee(source.getId())) {
            throw new ConflitMetierException("SOURCE_UTILISEE",
                    "La source " + source.getCode() + " finance des lignes d'un exercice en cours d'exécution : "
                            + "elle ne pourra être désactivée qu'après la clôture de l'exercice.");
        }
    }

    private static void exigerActive(SourceFinancementEntity source) {
        if (!source.isActif()) {
            throw new ConflitMetierException("SOURCE_INACTIVE", "La source " + source.getCode() + " est désactivée.");
        }
    }

    private static void exigerInactive(SourceFinancementEntity source) {
        if (source.isActif()) {
            throw new ConflitMetierException("SOURCE_DEJA_ACTIVE", "La source " + source.getCode() + " est déjà active.");
        }
    }

    private void refuserSiDemandeEnAttente(UUID sourceId, String code) {
        circuit.refuserSiDemandeEnAttente(TYPE, sourceId, "SOURCE_DEMANDE_EN_ATTENTE",
                "Une demande sur la source " + code + " attend déjà sa validation.");
    }

    private SubmissionOutput soumettre(UUID sourceId, String libelle, DemandeSourceEvent demande,
                                       SignalementDoublon doublon) {
        UUID demandeId = circuit.soumettre(TYPE, sourceId, demande.versCharge(), demande.operation().typeMakerChecker(),
                doublon);
        log.info("Sources de financement : {} de « {} » soumise (demande {}).", demande.operation(), libelle, demandeId);
        return new SubmissionOutput(demandeId, sourceId);
    }

    private SubmissionOutput soumettre(UUID sourceId, String code, DemandeSourceEvent demande, Map<String, Object> avant) {
        UUID demandeId = circuit.soumettreChangement(TYPE, sourceId, demande.versCharge(), avant,
                demande.operation().typeMakerChecker());
        log.info("Sources de financement : {} de {} soumise (demande {}).", demande.operation(), code, demandeId);
        return new SubmissionOutput(demandeId, sourceId);
    }

    private SourceFinancementEntity trouver(UUID id) {
        return sourceRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Aucune source de financement ne porte cet identifiant."));
    }

    private static String obligatoire(String texte, String code, String message) {
        String valeur = facultatif(texte);
        if (valeur == null) {
            throw new RequeteInvalideException(code, message);
        }
        return valeur;
    }

    private static String facultatif(String texte) {
        return texte == null || texte.isBlank() ? null : texte.strip();
    }

    private static ConflitMetierException codeExistant(String code) {
        return new ConflitMetierException("CODE_SOURCE_EXISTANT",
                "Le code " + code + " est déjà utilisé par une source de financement, active ou désactivée.");
    }
}
