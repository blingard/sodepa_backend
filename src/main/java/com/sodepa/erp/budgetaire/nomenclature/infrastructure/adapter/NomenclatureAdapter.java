package com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.CodeReferentiel;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.ProjectionDemande;
import com.sodepa.erp.budgetaire.commun.UsageReferentiels;
import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.nomenclature.application.inputs.ChangerEtatElementInput;
import com.sodepa.erp.budgetaire.nomenclature.application.inputs.CreerElementInput;
import com.sodepa.erp.budgetaire.nomenclature.application.inputs.DeciderDemandeNomenclatureInput;
import com.sodepa.erp.budgetaire.nomenclature.application.inputs.ModifierElementInput;
import com.sodepa.erp.budgetaire.nomenclature.application.outputs.ElementProgrammatiqueOutput;
import com.sodepa.erp.budgetaire.nomenclature.application.outputs.NoeudNomenclatureOutput;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.regles.RegleCreationElement;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.IndicateurElement;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.event.DemandeNomenclatureEvent;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Year;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Règles de la nomenclature budgétaire : programmes et actions (US-BUD-104),
 * activités et tâches avec leurs indicateurs (US-BUD-105).
 *
 * <p>
 * Les quatre niveaux suivent les mêmes règles : chacun se rattache à un
 * élément actif du niveau juste au-dessus, et seul le programme exige un
 * responsable. Les indicateurs et leurs cibles accompagnent le libellé : ils
 * se saisissent à la création et se remplacent d'un bloc à la modification.
 * </p>
 *
 * <p>
 * Toute écriture passe par le maker-checker : création, modification,
 * désactivation et réactivation. Chaque règle est contrôlée deux fois, à la
 * demande pour répondre tout de suite, puis à la validation, parce que l'arbre
 * a pu changer entre-temps (parent désactivé, enfant ajouté, code pris).
 * </p>
 *
 * <p>
 * Le code d'un élément est attribué à sa création réelle, d'après son rang
 * sous son parent ({@link #nouveauCode}) : {@code 2027-01} pour un programme
 * créé en 2027, {@code 2027-0101} pour sa première action, et ainsi de suite.
 * L'identifiant est tiré à la soumission ; un élément de même libellé sous le
 * même parent est un doublon probable ({@link RegleCreationElement}). Une
 * seule demande à la fois peut attendre sur un élément existant.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NomenclatureAdapter {

    private final ElementProgrammatiqueRepository elementRepository;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final UserRepository utilisateurRepository;
    private final UsageReferentiels usageReferentiels;
    private final Clock horloge;
    private final ControleCreation controleCreation;
    private final RegleCreationElement regle;

    /** Au-delà, l'élément est sans doute à découper : le PPA en suit quelques-uns par élément. */
    static final int INDICATEURS_MAX = 10;

    // ─── Demandes ───────────────────────────────────────────────────────────

    /**
     * Soumet la création d'un élément, de n'importe quel niveau.
     *
     * @throws com.sodepa.erp.share.doublons.CreationContesteeException niveau, libellé, parent, responsable ou
     *         indicateurs refusés (400, sous leur champ), ou élément de même libellé sous le même parent sans motif
     *         qui maintienne la création (409)
     */
    @Transactional
    public SubmissionOutput initCreer(CreerElementInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_BUDGET_NOMENCLATURE);

        refuserSiPlanEnAttente();
        SignalementDoublon doublon = controleCreation.exiger(regle, input, input.motifDoublon());
        DemandeNomenclatureEvent demande = demandeDeCreation(input);
        UUID elementId = UUID.randomUUID();
        UUID demandeId = circuit.soumettre(MakerCheckerEntityName.BUDGET_NOMENCLATURE, elementId, demande.versCharge(),
                demande.operation().typeMakerChecker(), doublon);
        log.info("Nomenclature : création de {} « {} » soumise (demande {}).", demande.niveau(), demande.libelle(),
                demandeId);
        return new SubmissionOutput(demandeId, elementId);
    }

    /** Contrôle une création sans rien écrire : refus champ par champ, élément de même libellé sous le même parent. */
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreation(CreerElementInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_BUDGET_NOMENCLATURE);
        return controleCreation.verifier(regle, input);
    }

    /**
     * Règles d'une création, chacune sous son champ : niveau, libellé, parent
     * actif du niveau juste au-dessus, responsable d'un programme,
     * indicateurs. Le doublon relève de la clé de {@link RegleCreationElement}.
     * N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerCreation(CreerElementInput input, Constats constats) {
        NiveauProgrammatique niveau = constats.obtenir("niveau", () -> niveauGere(input.niveau()));
        constats.verifier("libelle", () -> libelleValide(input.libelle()));
        if (niveau != null) {
            constats.verifier("parentId", () -> controlerParent(niveau, input.parentId()));
        } else if (input.parentId() != null && !elementRepository.existsById(input.parentId())) {
            constats.refuser("parentId", "PARENT_INVALIDE", "Le parent désigné n'existe pas dans la nomenclature.");
        }
        constats.verifier("responsableId", () -> controlerResponsable(niveau, input.responsableId()));
        constats.verifier("indicateurs", () -> indicateursValides(input.indicateurs()));
    }

    /** La création normalisée ; le code attend la création réelle. */
    private DemandeNomenclatureEvent demandeDeCreation(CreerElementInput input) {
        return DemandeNomenclatureEvent.creation(niveauGere(input.niveau()), null, libelleValide(input.libelle()),
                facultatif(input.description()), input.parentId(), input.responsableId(),
                indicateursValides(input.indicateurs()));
    }

    /**
     * Crée un élément au terme d'un circuit de validation, par la même méthode
     * qu'une demande acceptée.
     *
     * @param makerId   compte qui a saisi l'élément
     * @param checkerId compte qui a approuvé le circuit en dernier
     */
    @Transactional
    public UUID creerDepuisCircuit(CreerElementInput input, UUID makerId, UUID checkerId) {
        DemandeNomenclatureEvent demande = demandeDeCreation(input);
        UUID elementId = UUID.randomUUID();
        creer(circuit.demandeDeCircuit(MakerCheckerEntityName.BUDGET_NOMENCLATURE, elementId, makerId),
                demande, elementId, String.valueOf(checkerId));
        return elementId;
    }

    /** Soumet la modification du libellé, de la description, du responsable ou des indicateurs. */
    @Transactional
    public SubmissionOutput initModifier(ModifierElementInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_NOMENCLATURE);

        ElementProgrammatiqueEntity element = trouver(input.id());
        exigerActif(element);
        String libelle = libelleValide(input.libelle());
        String description = facultatif(input.description());
        controlerResponsable(element.getNiveau(), input.responsableId());
        List<IndicateurCible> indicateurs = indicateursValides(input.indicateurs());
        if (libelle.equals(element.getLibelle())
                && Objects.equals(description, element.getDescription())
                && Objects.equals(input.responsableId(), element.getResponsableId())
                && memesIndicateurs(indicateurs, element.getIndicateurs())) {
            throw new RequeteInvalideException("AUCUNE_MODIFICATION",
                    "La demande ne change rien à l'élément " + element.getCode() + ".");
        }

        refuserSiDemandeEnAttente(element.getId(), element.getCode());
        return soumettre(element.getId(),
                DemandeNomenclatureEvent.modification(libelle, description, input.responsableId(), indicateurs),
                element.getCode(), ficheEnVigueur(element));
    }

    /**
     * Soumet la désactivation d'un élément.
     *
     * <p>Un élément désactivé reste dans l'arbre pour les exercices qui le
     * citent ; il ne reçoit plus ni ligne ni enfant. Le motif est obligatoire :
     * il reste affiché sur la fiche tant que l'élément est inactif.</p>
     */
    @Transactional
    public SubmissionOutput initDesactiver(ChangerEtatElementInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_NOMENCLATURE);

        String motif = facultatif(input.motif());
        if (motif == null) {
            throw new RequeteInvalideException("MOTIF_OBLIGATOIRE", "Indiquez le motif de la désactivation.");
        }
        ElementProgrammatiqueEntity element = trouver(input.id());
        if (!element.isActif()) {
            throw new ConflitMetierException("ELEMENT_DEJA_INACTIF",
                    "L'élément " + element.getCode() + " est déjà désactivé.");
        }
        controlerDesactivable(element);

        refuserSiDemandeEnAttente(element.getId(), element.getCode());
        return soumettre(element.getId(),
                DemandeNomenclatureEvent.changementEtat(OperationReferentiel.DESACTIVER, motif), element.getCode(),
                Map.of("actif", true));
    }

    /** Soumet la réactivation d'un élément désactivé. */
    @Transactional
    public SubmissionOutput initReactiver(ChangerEtatElementInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_NOMENCLATURE);

        ElementProgrammatiqueEntity element = trouver(input.id());
        if (element.isActif()) {
            throw new ConflitMetierException("ELEMENT_DEJA_ACTIF",
                    "L'élément " + element.getCode() + " est déjà actif.");
        }
        controlerParentActif(element);

        refuserSiDemandeEnAttente(element.getId(), element.getCode());
        return soumettre(element.getId(),
                DemandeNomenclatureEvent.changementEtat(OperationReferentiel.REACTIVER, facultatif(input.motif())),
                element.getCode(), Map.of("actif", false));
    }

    /**
     * Tranche une demande portant sur la nomenclature.
     *
     * <p>
     * Mêmes garde-fous que pour l'exercice : demande relue en base, auteur
     * comparé à l'identifiant enregistré, motif exigé pour un rejet. Si une
     * règle n'est plus respectée au moment de valider, la validation est
     * refusée et la demande reste en attente : le validateur la rejette alors
     * avec le motif affiché.
     * </p>
     */
    @Transactional
    public void decider(DeciderDemandeNomenclatureInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE);

        CircuitReferentielBudgetaire.DecisionOuverte decision = circuit.ouvrirDecision(
                MakerCheckerEntityName.BUDGET_NOMENCLATURE, input.requestId(), input.decision(), input.notes(),
                "Aucune demande sur la nomenclature budgétaire ne porte cet identifiant.");
        if (decision.acceptee()) {
            appliquer(decision.demande(), decision.validateur());
        }
        circuit.cloturer(decision, input.notes());
    }

    // ─── Lectures ───────────────────────────────────────────────────────────

    /**
     * L'arbre complet de la nomenclature, programmes en tête, enfants triés par code.
     *
     * <p>
     * Non paginé, par exception à la règle du dépôt : un arbre coupé en pages
     * n'a pas de sens, et la nomenclature de la SODEPA compte au plus quelques
     * centaines d'éléments, lus en une requête.
     * </p>
     *
     * @param inclureInactifs vrai pour montrer aussi les éléments désactivés
     */
    @Transactional(readOnly = true)
    public List<NoeudNomenclatureOutput> arbre(boolean inclureInactifs) {
        utilsService.hasPermission(Permissions.GET_BUDGET_NOMENCLATURE_INFO);

        List<ElementProgrammatiqueEntity> elements = elementRepository.findAll(Sort.by("code")).stream()
                .filter(e -> inclureInactifs || e.isActif())
                .toList();
        Map<UUID, String> noms = nomsDesResponsables(elements);
        Map<UUID, List<ElementProgrammatiqueEntity>> parParent = new HashMap<>();
        List<ElementProgrammatiqueEntity> racines = new ArrayList<>();
        for (ElementProgrammatiqueEntity e : elements) {
            if (e.getParentId() == null) {
                racines.add(e);
            } else {
                parParent.computeIfAbsent(e.getParentId(), k -> new ArrayList<>()).add(e);
            }
        }
        return racines.stream().map(r -> noeud(r, parParent, noms)).toList();
    }

    /** Fiche d'un élément. */
    @Transactional(readOnly = true)
    public ElementProgrammatiqueOutput consulter(UUID id) {
        utilsService.hasPermission(Permissions.GET_BUDGET_NOMENCLATURE_INFO);

        ElementProgrammatiqueEntity element = trouver(id);
        return fiche(element, circuit.noms(Stream.of(element.getCreePar(), element.getValidePar(),
                element.getModifiePar()).filter(Objects::nonNull)));
    }

    /** Fiche d'un élément, avec le code de son parent et le nom de son responsable. */
    private ElementProgrammatiqueOutput fiche(ElementProgrammatiqueEntity element, NomsActeurs noms) {
        String parentCode = element.getParentId() == null ? null
                : elementRepository.findById(element.getParentId()).map(ElementProgrammatiqueEntity::getCode).orElse(null);
        return ElementProgrammatiqueOutput.depuis(element, parentCode,
                nomDuResponsable(nomsDesResponsables(List.of(element)), element.getResponsableId()), noms);
    }

    /**
     * Demandes en attente que l'appelant peut trancher, avec leur contenu.
     *
     * <p>Les siennes sont écartées : il ne pourrait que se les voir refuser.</p>
     */
    @Transactional(readOnly = true)
    public PageRecord<DemandeBudgetaireOutput<ElementProgrammatiqueOutput>> demandesEnAttente(Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE);

        return circuit.demandesEnAttente(MakerCheckerEntityName.BUDGET_NOMENCLATURE, pageable, this::projeter);
    }

    /**
     * L'élément tel que la demande le laisserait, et tel qu'il est, avec le
     * code du parent et le nom du responsable résolus. Aucune règle n'est
     * rejouée : elles le seront à la validation.
     */
    private ProjectionDemande<ElementProgrammatiqueOutput> projeter(MakerCheckerRequestEntity demande) {
        DemandeNomenclatureEvent charge = DemandeNomenclatureEvent.depuisCharge(demande.getPayload());
        UUID elementId = UUID.fromString(demande.getEntityPk());
        if (charge.operation() == OperationReferentiel.CREER) {
            return ProjectionDemande.creation(
                    fiche(nouvelElement(demande, charge, elementId), NomsActeurs.AUCUN));
        }
        ElementProgrammatiqueEntity element = trouver(elementId);
        ElementProgrammatiqueEntity projete = element.toBuilder().build();
        reporter(projete, charge);
        return new ProjectionDemande<>(charge.operation(), charge.motif(), fiche(projete, NomsActeurs.AUCUN),
                fiche(element, NomsActeurs.AUCUN));
    }

    // ─── Application d'une demande validée ──────────────────────────────────

    private void appliquer(MakerCheckerRequestEntity demande, String validateur) {
        DemandeNomenclatureEvent charge = DemandeNomenclatureEvent.depuisCharge(demande.getPayload());
        UUID elementId = UUID.fromString(demande.getEntityPk());
        if (charge.operation() == OperationReferentiel.CREER) {
            creer(demande, charge, elementId, validateur);
            return;
        }

        ElementProgrammatiqueEntity element = trouver(elementId);
        switch (charge.operation()) {
            case MODIFIER -> {
                exigerActif(element);
                controlerResponsable(element.getNiveau(), charge.responsableId());
                indicateursValides(charge.indicateurs());
            }
            case DESACTIVER -> {
                if (!element.isActif()) {
                    throw new ConflitMetierException("ELEMENT_DEJA_INACTIF",
                            "L'élément " + element.getCode() + " est déjà désactivé.");
                }
                controlerDesactivable(element);
            }
            case REACTIVER -> {
                if (element.isActif()) {
                    throw new ConflitMetierException("ELEMENT_DEJA_ACTIF",
                            "L'élément " + element.getCode() + " est déjà actif.");
                }
                controlerParentActif(element);
            }
            default -> throw new IllegalStateException("Opération déjà traitée : " + charge.operation());
        }
        reporter(element, charge);
        element.setModifiePar(demande.getMakerId());
        element.setModifieLe(horloge.instant());
        try {
            elementRepository.saveAndFlush(element);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new ConflitMetierException("ELEMENT_MODIFIE_ENTRE_TEMPS",
                    "L'élément " + element.getCode() + " vient d'être modifié : rechargez-le avant de décider.");
        }
        log.info("Nomenclature : {} de l'élément {} appliquée (demande {}).",
                charge.operation(), element.getCode(), demande.getId());
    }

    private void creer(MakerCheckerRequestEntity demande, DemandeNomenclatureEvent charge, UUID elementId,
                       String validateur) {
        // L'arbre a pu changer pendant la validation : parent désactivé, responsable parti.
        controleCreation.exigerALaCreation(regle, new CreerElementInput(charge.niveau(), charge.libelle(),
                charge.description(), charge.parentId(), charge.responsableId(), charge.indicateurs(), null));
        // Une demande soumise avant l'attribution des codes porte encore le sien.
        String code = charge.code() != null ? charge.code() : nouveauCode(charge.parentId());

        ElementProgrammatiqueEntity element = nouvelElement(demande, charge, elementId);
        element.setCode(code);
        element.setValidePar(validateur);
        element.setValideLe(horloge.instant());
        try {
            // Écriture immédiate : une validation concurrente du même code échoue
            // ici, sur la contrainte d'unicité, et non au commit en 500.
            elementRepository.saveAndFlush(element);
        } catch (DataIntegrityViolationException e) {
            throw codeExistant(code);
        }
        log.info("Nomenclature : {} {} créé (demande {}).", charge.niveau(), code, demande.getId());
    }

    /**
     * Code d'un nouvel élément, d'après son rang : un programme reçoit
     * {@code AAAA-NN} (année de sa création), un enfant le code de son parent
     * suivi de {@code NN}. Le rang suit le nombre d'éléments déjà présents à
     * cet endroit de l'arbre, sur deux chiffres (trois au-delà de 99) ; un
     * code déjà pris est sauté.
     */
    public String nouveauCode(UUID parentId) {
        String prefixe;
        long rang;
        if (parentId == null) {
            prefixe = Year.now(horloge).getValue() + "-";
            rang = elementRepository.countByParentIdIsNullAndCodeStartingWith(prefixe);
        } else {
            prefixe = elementRepository.findById(parentId).map(ElementProgrammatiqueEntity::getCode)
                    .orElseThrow(() -> new RequeteInvalideException("PARENT_INVALIDE",
                            "Le parent désigné n'existe pas dans la nomenclature."));
            rang = elementRepository.countByParentId(parentId);
        }
        for (int essai = 0; essai < 1000; essai++) {
            rang++;
            String code = prefixe + String.format(rang > 99 ? "%03d" : "%02d", rang);
            if (!elementRepository.existsByCode(code)) {
                return CodeReferentiel.valide(code);
            }
        }
        throw new IllegalStateException("Aucun code libre sous « " + prefixe + " » dans la nomenclature.");
    }

    /** L'élément que crée la demande, avant validation ; sert aussi à l'aperçu du valideur. */
    private static ElementProgrammatiqueEntity nouvelElement(MakerCheckerRequestEntity demande,
                                                             DemandeNomenclatureEvent charge, UUID elementId) {
        return ElementProgrammatiqueEntity.builder()
                .id(elementId)
                .code(charge.code())
                .libelle(charge.libelle())
                .description(charge.description())
                .niveau(charge.niveau())
                .parentId(charge.parentId())
                .responsableId(charge.responsableId())
                .indicateurs(versStockage(charge.indicateurs()))
                .actif(true)
                .demandeCreationId(demande.getId())
                .creePar(demande.getMakerId())
                .creeLe(demande.getCreatedAt())
                .build();
    }

    /**
     * Reporte sur l'élément ce que change une demande autre qu'une création.
     * Partagé par l'application et l'aperçu : le valideur voit exactement ce
     * qui sera écrit.
     */
    private static void reporter(ElementProgrammatiqueEntity element, DemandeNomenclatureEvent charge) {
        switch (charge.operation()) {
            case MODIFIER -> {
                element.setLibelle(charge.libelle());
                element.setDescription(charge.description());
                element.setResponsableId(charge.responsableId());
                element.setIndicateurs(versStockage(charge.indicateurs()));
            }
            case DESACTIVER -> {
                element.setActif(false);
                element.setMotifDesactivation(charge.motif());
            }
            case REACTIVER -> {
                element.setActif(true);
                element.setMotifDesactivation(null);
                // Réactivé à la main, l'élément n'attend plus le retrait qu'un plan lui avait programmé.
                element.setRetraitPrevuLe(null);
                element.setRetraitVersionId(null);
            }
            default -> throw new IllegalStateException("Opération sans report : " + charge.operation());
        }
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    private NiveauProgrammatique niveauGere(NiveauProgrammatique niveau) {
        if (niveau == null) {
            throw new RequeteInvalideException("NIVEAU_OBLIGATOIRE",
                    "Indiquez le niveau de l'élément : programme, action, activité ou tâche.");
        }
        return niveau;
    }

    private static String libelleValide(String libelle) {
        String valeur = facultatif(libelle);
        if (valeur == null) {
            throw new RequeteInvalideException("LIBELLE_OBLIGATOIRE", "Indiquez le libellé de l'élément.");
        }
        return valeur;
    }

    /**
     * Le parent doit exister, être du niveau juste au-dessus et actif.
     * Un programme n'a pas de parent.
     */
    private void controlerParent(NiveauProgrammatique niveau, UUID parentId) {
        NiveauProgrammatique attendu = niveau.niveauParent();
        if (attendu == null) {
            if (parentId != null) {
                throw new RequeteInvalideException("PARENT_INVALIDE", "Un programme ne se rattache à aucun parent.");
            }
            return;
        }
        String phrase = majuscule(niveau.avecArticle()) + " se rattache à " + attendu.avecArticle();
        if (parentId == null) {
            throw new RequeteInvalideException("PARENT_INVALIDE", phrase + " : indiquez-le.");
        }
        ElementProgrammatiqueEntity parent = elementRepository.findById(parentId)
                .orElseThrow(() -> new RequeteInvalideException("PARENT_INVALIDE",
                        "Le parent désigné n'existe pas dans la nomenclature."));
        if (parent.getNiveau() != attendu) {
            throw new RequeteInvalideException("PARENT_INVALIDE",
                    phrase + ", pas à " + parent.getNiveau().avecArticle() + " (" + parent.getCode() + ").");
        }
        if (!parent.isActif()) {
            throw new ConflitMetierException("PARENT_INACTIF",
                    "L'élément " + parent.getCode() + " est désactivé : il ne reçoit plus de nouvel élément.");
        }
    }

    /**
     * Indicateurs nettoyés et contrôlés : libellé et unité obligatoires, cible
     * positive ou nulle avec quatre décimales au plus, pas deux fois le même
     * libellé, {@value #INDICATEURS_MAX} au plus. Le message cite le rang de
     * l'indicateur fautif, pour que l'écran le désigne.
     */
    private static List<IndicateurCible> indicateursValides(List<IndicateurCible> indicateurs) {
        if (indicateurs == null || indicateurs.isEmpty()) {
            return List.of();
        }
        if (indicateurs.size() > INDICATEURS_MAX) {
            throw new RequeteInvalideException("INDICATEUR_INVALIDE",
                    "Un élément porte au plus " + INDICATEURS_MAX + " indicateurs.");
        }
        List<IndicateurCible> valides = new ArrayList<>();
        Set<String> libelles = new HashSet<>();
        for (int i = 0; i < indicateurs.size(); i++) {
            IndicateurCible indicateur = indicateurs.get(i);
            String rang = "Indicateur n° " + (i + 1) + " : ";
            String libelle = facultatif(indicateur.libelle());
            if (libelle == null || libelle.length() > 255) {
                throw new RequeteInvalideException("INDICATEUR_INVALIDE",
                        rang + "indiquez ce que l'on mesure, en 255 caractères au plus.");
            }
            String unite = facultatif(indicateur.unite());
            if (unite == null || unite.length() > 30) {
                throw new RequeteInvalideException("INDICATEUR_INVALIDE",
                        rang + "indiquez l'unité de la cible (%, têtes, doses…), en 30 caractères au plus.");
            }
            BigDecimal cible = indicateur.cible();
            if (cible == null || cible.signum() < 0 || cible.stripTrailingZeros().scale() > 4
                    || cible.precision() - cible.scale() > 14) {
                throw new RequeteInvalideException("INDICATEUR_INVALIDE",
                        rang + "la cible doit être un nombre positif ou nul, avec quatre décimales au plus.");
            }
            if (!libelles.add(libelle.toLowerCase(java.util.Locale.ROOT))) {
                throw new RequeteInvalideException("INDICATEUR_INVALIDE",
                        rang + "« " + libelle + " » est déjà suivi par cet élément.");
            }
            valides.add(new IndicateurCible(libelle, unite, sansZeros(cible)));
        }
        return valides;
    }

    private static List<IndicateurElement> versStockage(List<IndicateurCible> indicateurs) {
        List<IndicateurElement> stockes = new ArrayList<>();
        if (indicateurs != null) {
            indicateurs.forEach(i -> stockes.add(new IndicateurElement(i.libelle(), i.unite(), i.cible())));
        }
        return stockes;
    }

    /** Mêmes indicateurs, dans le même ordre, cibles comparées en valeur (95 = 95,0000). */
    private static boolean memesIndicateurs(List<IndicateurCible> voulus, List<IndicateurElement> actuels) {
        if (voulus.size() != actuels.size()) {
            return false;
        }
        for (int i = 0; i < voulus.size(); i++) {
            IndicateurCible v = voulus.get(i);
            IndicateurElement a = actuels.get(i);
            if (!v.libelle().equals(a.getLibelle()) || !v.unite().equals(a.getUnite())
                    || v.cible().compareTo(a.getCible()) != 0) {
                return false;
            }
        }
        return true;
    }

    private static BigDecimal sansZeros(BigDecimal valeur) {
        BigDecimal v = valeur.stripTrailingZeros();
        return v.scale() < 0 ? v.setScale(0) : v;
    }

    /** Réactiver un enfant sous un parent désactivé recréerait une branche morte. */
    private void controlerParentActif(ElementProgrammatiqueEntity element) {
        if (element.getParentId() == null) {
            return;
        }
        elementRepository.findById(element.getParentId())
                .filter(parent -> !parent.isActif())
                .ifPresent(parent -> {
                    throw new ConflitMetierException("PARENT_INACTIF",
                            "L'élément " + parent.getCode() + " est désactivé : réactivez-le d'abord.");
                });
    }

    /**
     * Le responsable est un utilisateur actif de l'ERP : il recevra les
     * notifications et la consultation de son programme. Obligatoire pour un
     * programme, facultatif en dessous.
     */
    private void controlerResponsable(NiveauProgrammatique niveau, UUID responsableId) {
        if (responsableId == null) {
            if (niveau == NiveauProgrammatique.PROGRAMME) {
                throw new RequeteInvalideException("RESPONSABLE_INVALIDE", "Désignez le responsable du programme.");
            }
            return;
        }
        boolean actif = utilisateurRepository.findById(responsableId).map(UtilisateurEntity::isActif).orElse(false);
        if (!actif) {
            throw new RequeteInvalideException("RESPONSABLE_INVALIDE",
                    "Le responsable désigné n'est pas un utilisateur actif de l'ERP.");
        }
    }

    /**
     * Pas de désactivation en cascade : chaque enfant se désactive d'abord,
     * pour que personne ne retire une branche entière sans la voir. Un élément
     * qui porte du budget en cours d'exécution ne se désactive pas.
     */
    private void controlerDesactivable(ElementProgrammatiqueEntity element) {
        if (elementRepository.existsByParentIdAndActifTrue(element.getId())) {
            throw new ConflitMetierException("ELEMENT_A_DES_ENFANTS_ACTIFS",
                    "L'élément " + element.getCode() + " a encore des éléments actifs : désactivez-les d'abord.");
        }
        if (usageReferentiels.elementUtilise(element.getId())) {
            throw new ConflitMetierException("ELEMENT_UTILISE",
                    "L'élément " + element.getCode() + " porte des lignes d'un exercice en cours d'exécution : "
                            + "il ne pourra être désactivé qu'après la clôture de l'exercice.");
        }
    }

    private void exigerActif(ElementProgrammatiqueEntity element) {
        if (!element.isActif()) {
            throw new ConflitMetierException("ELEMENT_INACTIF",
                    "L'élément " + element.getCode() + " est désactivé : réactivez-le avant de le modifier.");
        }
    }

    /**
     * Une seule demande à la fois par élément : sans ce contrôle, deux
     * demandes contradictoires (modifier et désactiver) pouvaient être
     * validées l'une après l'autre sans que personne voie l'autre.
     */
    private void refuserSiDemandeEnAttente(UUID elementId, String code) {
        refuserSiPlanEnAttente();
        circuit.refuserSiDemandeEnAttente(MakerCheckerEntityName.BUDGET_NOMENCLATURE, elementId, "NOMENCLATURE_DEMANDE_EN_ATTENTE",
                "Une demande sur l'élément " + code + " attend déjà sa validation.");
    }

    /** Un import de plan porte sur tout l'arbre : ses écarts deviendraient faux (US-BUD-106, D9). */
    private void refuserSiPlanEnAttente() {
        if (!circuit.demandesNonExpirees(MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION).isEmpty()) {
            throw new ConflitMetierException("PLAN_EN_ATTENTE",
                    "Un plan de codification attend sa validation : la nomenclature ne se modifie pas "
                            + "avant sa décision.");
        }
    }

    /** Ce que la modification remplace : la fiche en vigueur, sous la forme d'une demande. */
    private static Map<String, Object> ficheEnVigueur(ElementProgrammatiqueEntity element) {
        return DemandeNomenclatureEvent.modification(element.getLibelle(), element.getDescription(),
                element.getResponsableId(), element.getIndicateurs().stream()
                        .map(i -> new IndicateurCible(i.getLibelle(), i.getUnite(), i.getCible())).toList())
                .versCharge();
    }

    private SubmissionOutput soumettre(UUID elementId, DemandeNomenclatureEvent demande, String code,
                                       Map<String, Object> avant) {
        UUID demandeId = circuit.soumettreChangement(MakerCheckerEntityName.BUDGET_NOMENCLATURE, elementId,
                demande.versCharge(), avant, demande.operation().typeMakerChecker());
        log.info("Nomenclature : {} de l'élément {} soumise (demande {}).", demande.operation(), code, demandeId);
        return new SubmissionOutput(demandeId, elementId);
    }

    private ElementProgrammatiqueEntity trouver(UUID id) {
        return elementRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Aucun élément de la nomenclature ne porte cet identifiant."));
    }

    private Map<UUID, String> nomsDesResponsables(Collection<ElementProgrammatiqueEntity> elements) {
        List<UUID> ids = elements.stream().map(ElementProgrammatiqueEntity::getResponsableId)
                .filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return utilisateurRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(UtilisateurEntity::getId, u -> (u.getPrenom() + " " + u.getNom()).strip()));
    }

    /** Une action peut n'avoir aucun responsable : {@code Map.of()} refuse une clé nulle. */
    private static String nomDuResponsable(Map<UUID, String> noms, UUID responsableId) {
        return responsableId == null ? null : noms.get(responsableId);
    }

    private static NoeudNomenclatureOutput noeud(ElementProgrammatiqueEntity e,
                                                 Map<UUID, List<ElementProgrammatiqueEntity>> parParent,
                                                 Map<UUID, String> noms) {
        List<NoeudNomenclatureOutput> enfants = parParent.getOrDefault(e.getId(), List.of()).stream()
                .sorted(Comparator.comparing(ElementProgrammatiqueEntity::getCode))
                .map(enfant -> noeud(enfant, parParent, noms))
                .toList();
        return new NoeudNomenclatureOutput(e.getId(), e.getCode(), e.getLibelle(), e.getNiveau(),
                e.getResponsableId(), nomDuResponsable(noms, e.getResponsableId()), e.isActif(),
                e.isActif() ? e.getRetraitPrevuLe() : null, enfants);
    }

    private static ConflitMetierException codeExistant(String code) {
        return new ConflitMetierException("CODE_NOMENCLATURE_EXISTANT",
                "Le code " + code + " est déjà utilisé dans la nomenclature, par un élément actif ou désactivé.");
    }

    private static String facultatif(String texte) {
        return texte == null || texte.isBlank() ? null : texte.strip();
    }

    private static String majuscule(String texte) {
        return Character.toUpperCase(texte.charAt(0)) + texte.substring(1);
    }
}
