package com.sodepa.erp.budgetaire.ligne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.ProjectionDemande;
import com.sodepa.erp.budgetaire.commun.Taux;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.SituationLigneEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ListerLignesInput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ModifierLigneInput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.LigneBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.TotalSectionOutput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.regles.RegleCreationLigne;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.event.DemandeLigneEvent;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.Constats;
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

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Règles des lignes budgétaires (US-BUD-109, F-BUD-026).
 *
 * <p>
 * Une ligne croise exercice × structure × élément × nature, combinaison
 * unique ; elle porte une source de financement et un crédit initial. Elle se
 * crée, se modifie et se supprime sous maker-checker, et seulement tant que
 * l'exercice est en préparation : une fois le budget approuvé par le CA, ses
 * lignes sont figées, et un crédit exécutoire ne change que par une
 * réallocation (lot B3).
 * </p>
 *
 * <p>
 * Le crédit se porte au niveau le plus fin de la nomenclature : sur un
 * élément sans enfant actif, et jamais à la fois, pour une même structure et
 * un même exercice, sur un élément et sur l'un de ses ascendants ou
 * descendants. Sinon, les totaux par programme (US-BUD-110) compteraient deux
 * fois le même crédit.
 * </p>
 *
 * <p>
 * Toutes les règles sont rejouées à la validation : un référentiel a pu être
 * désactivé, ou l'exercice approuvé, entre la demande et la décision.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LigneBudgetaireAdapter {

    private static final MakerCheckerEntityName TYPE = MakerCheckerEntityName.BUDGET_LIGNE;

    /** Mille milliards de FCFA : au-delà, la saisie est une erreur de frappe. */
    public static final long CREDIT_MAX = 1_000_000_000_000L;

    private final LigneBudgetaireRepository ligneRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final StructureBudgetaireRepository structureRepository;
    private final UniteOrganisationnelleRepository uniteRepository;
    private final ElementProgrammatiqueRepository elementRepository;
    private final NatureBudgetaireRepository natureRepository;
    private final CompteRepository compteRepository;
    private final SourceFinancementRepository sourceRepository;
    private final SituationLigneRepository situationRepository;
    private final BrancheNomenclature branche;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final Clock horloge;
    private final ControleCreation controleCreation;
    private final RegleCreationLigne regle;
    private final PerimetreBudgetaire perimetre;
    /** Facultatif : les tranches de test qui n'importent pas l'adaptateur des lignes imputables s'en passent. */
    private final org.springframework.beans.factory.ObjectProvider<com.sodepa.erp.budgetaire.ligne.application.LignesImputables> imputables;

    /** Droits de qui saisit une imputation : choisir la ligne fait partie de la saisie (US-BUD-241). */
    private static final Permissions[] CHOISIR_UNE_LIGNE = {
            Permissions.LISTER_LIGNES_IMPUTABLES, Permissions.CREATE_EXPRESSION, Permissions.UPDATE_EXPRESSION,
            Permissions.CREATE_FOLDER, Permissions.ENGAGE_BUDGET, Permissions.CREATE_DEPENSE_REGIE};

    /**
     * Lignes imputables pour le sélecteur des saisies (expression de besoin,
     * dossier d'achat, dépense de régie) : codes, libellés et disponible des
     * lignes de son périmètre, exercices ouverts à la dépense, au plus 50.
     */
    public List<com.sodepa.erp.budgetaire.ligne.application.LignesImputables.LigneImputable> lignesImputables(String recherche) {
        utilsService.hasAnyPermission(CHOISIR_UNE_LIGNE);
        return imputables.getObject().rechercher(recherche);
    }

    /**
     * Identifiant d'une ligne, déduit de sa combinaison : deux demandes de
     * création de la même ligne visent le même objet, et la seconde est refusée
     * tant que la première attend.
     */
    public static UUID identifiantPour(UUID exerciceId, UUID structureId, UUID elementId, UUID natureId) {
        String cle = "sodepa-budget-ligne-" + exerciceId + "/" + structureId + "/" + elementId + "/" + natureId;
        return UUID.nameUUIDFromBytes(cle.getBytes(StandardCharsets.UTF_8));
    }

    /** Les quatre dimensions d'une ligne, contrôlées, et sa source. */
    private record Dimensions(ExerciceBudgetaireEntity exercice, StructureBudgetaireEntity structure,
                              UniteOrganisationnelleEntity unite, ElementProgrammatiqueEntity element,
                              NatureBudgetaireEntity nature, SourceFinancementEntity source) {

        /** « Ranch de Ndokayo × P01-A01-01-T01 × 6043 » : ce que l'utilisateur reconnaît. */
        String libelle() {
            return LigneBudgetaireAdapter.libelle(unite, element, nature);
        }
    }

    // ─── Demandes ───────────────────────────────────────────────────────────

    /**
     * Soumet la création d'une ligne.
     *
     * @throws com.sodepa.erp.share.doublons.CreationContesteeException une dimension, la source ou le crédit
     *         refusés (400, sous leur champ), ou la combinaison déjà budgétée ou en attente de l'être (409)
     */
    @Transactional
    public SubmissionOutput initCreer(CreerLigneInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_BUDGET_LIGNE);

        // La combinaison est une clé certaine : aucun motif ne force une seconde ligne.
        SignalementDoublon doublon = controleCreation.exiger(regle, input, null);
        perimetre.exigerAcces(input.structureId(), "Cette ligne");
        long credit = input.creditInitial();
        Dimensions d = dimensions(input.exerciceId(), input.structureId(), input.elementId(), input.natureId(),
                input.sourceId());
        UUID ligneId = identifiantPour(input.exerciceId(), input.structureId(), input.elementId(), input.natureId());
        // Une demande antérieure au contrôle des doublons n'a pas de clé : l'identifiant la retrouve.
        refuserSiDemandeEnAttente(ligneId, d.libelle());
        return soumettre(ligneId, d.libelle(), DemandeLigneEvent.creation(input.exerciceId(), input.structureId(),
                input.elementId(), input.natureId(), input.sourceId(), credit), doublon);
    }

    /** Contrôle une création de ligne sans rien écrire : refus champ par champ, combinaison déjà prise. */
    @Transactional(readOnly = true)
    public VerificationCreation verifierCreation(CreerLigneInput input) {
        utilsService.hasPermission(Permissions.INIT_CREATE_BUDGET_LIGNE);
        return controleCreation.verifier(regle, input);
    }

    /**
     * Règles d'une création, chacune sous son champ : crédit, exercice en
     * préparation, structure, élément et nature actifs, élément au niveau le
     * plus fin, source cohérente avec la nature, branche libre. La
     * combinaison déjà prise relève de la clé de {@link RegleCreationLigne}.
     * N'écrit rien.
     */
    @Transactional(readOnly = true)
    public void controlerCreation(CreerLigneInput input, Constats constats) {
        constats.verifier("creditInitial", () -> creditValide(input.creditInitial()));
        ExerciceBudgetaireEntity exercice = constats.obtenir("exerciceId", () -> exerciceOuvert(input.exerciceId()));
        StructureBudgetaireEntity structure = constats.obtenir("structureId", () -> structureActive(input.structureId()));
        ElementProgrammatiqueEntity element = constats.obtenir("elementId", () -> elementTerminal(input.elementId()));
        NatureBudgetaireEntity nature = constats.obtenir("natureId", () -> natureActive(input.natureId()));
        SourceFinancementEntity source = null;
        if (nature != null) {
            source = constats.obtenir("sourceId", () -> sourceValide(nature, input.sourceId(), null));
        } else if (input.sourceId() != null) {
            constats.verifier("sourceId", () -> sourceExistante(input.sourceId()));
        }
        if (exercice != null && structure != null && element != null && nature != null) {
            Dimensions d = new Dimensions(exercice, structure,
                    uniteRepository.findById(structure.getUniteId()).orElse(null), element, nature, source);
            constats.verifier("elementId", () -> {
                refuserElementRetire(exercice, element);
                controlerBranche(d);
            });
        }
    }

    /**
     * Crée une ligne au terme d'un circuit de validation, par la même méthode
     * qu'une demande acceptée, qui rejoue toutes les règles.
     *
     * @param makerId   compte qui a saisi la ligne
     * @param checkerId compte qui a approuvé le circuit en dernier
     */
    @Transactional
    public UUID creerDepuisCircuit(CreerLigneInput input, UUID makerId, UUID checkerId) {
        UUID ligneId = identifiantPour(input.exerciceId(), input.structureId(), input.elementId(), input.natureId());
        creer(circuit.demandeDeCircuit(TYPE, ligneId, makerId),
                DemandeLigneEvent.creation(input.exerciceId(), input.structureId(), input.elementId(), input.natureId(),
                        input.sourceId(), creditValide(input.creditInitial())),
                ligneId, String.valueOf(checkerId));
        return ligneId;
    }

    /** Soumet le changement de source ou de crédit. */
    @Transactional
    public SubmissionOutput initModifier(ModifierLigneInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_LIGNE);

        LigneBudgetaireEntity ligne = trouver(input.id());
        exigerPerimetre(ligne);
        exigerEnPreparation(exerciceDe(ligne));
        long credit = creditValide(input.creditInitial());
        NatureBudgetaireEntity nature = natureDe(ligne);
        sourceValide(nature, input.sourceId(), ligne.getSourceId());
        String libelle = libelle(ligne);
        if (credit == ligne.getCreditInitial() && Objects.equals(input.sourceId(), ligne.getSourceId())) {
            throw new RequeteInvalideException("AUCUNE_MODIFICATION", "La demande ne change rien à la ligne " + libelle + ".");
        }
        refuserSiDemandeEnAttente(ligne.getId(), libelle);
        return soumettre(ligne.getId(), libelle, DemandeLigneEvent.modification(input.sourceId(), credit), avant(ligne));
    }

    /** Soumet la suppression d'une ligne ; le motif est facultatif. */
    @Transactional
    public SubmissionOutput initSupprimer(ChangerEtatInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_LIGNE);

        LigneBudgetaireEntity ligne = trouver(input.id());
        exigerPerimetre(ligne);
        exigerEnPreparation(exerciceDe(ligne));
        String libelle = libelle(ligne);
        exigerSansMouvement(ligne, libelle);
        refuserSiDemandeEnAttente(ligne.getId(), libelle);
        return soumettre(ligne.getId(), libelle, DemandeLigneEvent.suppression(facultatif(input.motif())), avant(ligne));
    }

    /** Tranche une demande portant sur une ligne. */
    @Transactional
    public void decider(DeciderDemandeInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_LIGNE);

        CircuitReferentielBudgetaire.DecisionOuverte decision = circuit.ouvrirDecision(
                TYPE, input.requestId(), input.decision(), input.notes(),
                "Aucune demande sur une ligne budgétaire ne porte cet identifiant.");
        if (decision.acceptee()) {
            appliquer(decision.demande(), decision.validateur());
        }
        circuit.cloturer(decision, input.notes());
    }

    // ─── Lectures ───────────────────────────────────────────────────────────

    /** Lignes d'un exercice, dans le périmètre de l'utilisateur, triées par élément, structure puis nature. */
    @Transactional(readOnly = true)
    public PageRecord<LigneBudgetaireOutput> lister(ListerLignesInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);

        if (input.exerciceId() == null) {
            throw new RequeteInvalideException("EXERCICE_OBLIGATOIRE", "Indiquez l'exercice dont vous voulez les lignes.");
        }
        Perimetre visible = perimetre.courant();
        Page<LigneBudgetaireEntity> lignes = ligneRepository.rechercher(input.exerciceId(), input.structureId(),
                input.elementId(), input.natureId(), input.sourceId(), input.section(),
                visible.toutes(), visible.pourRequete(),
                CircuitReferentielBudgetaire.page(input.pageable(), Sort.unsorted()));
        List<LigneBudgetaireOutput> sorties = sorties(lignes.getContent());
        Map<UUID, LigneBudgetaireOutput> parId = sorties.stream()
                .collect(Collectors.toMap(LigneBudgetaireOutput::id, Function.identity()));
        return CircuitReferentielBudgetaire.versPageRecord(lignes.map(l -> parId.get(l.getId())));
    }

    /**
     * Nombre de lignes et crédit initial cumulé par section et par sens, avec
     * les filtres de la liste ; les couples sans ligne sont absents. Triés
     * dans l'ordre des sections (fonctionnement, investissement, produits),
     * puis dépense avant recette. L'écran sépare dépenses et recettes par le
     * sens, jamais par la section.
     */
    @Transactional(readOnly = true)
    public List<TotalSectionOutput> totaliser(ListerLignesInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);

        if (input.exerciceId() == null) {
            throw new RequeteInvalideException("EXERCICE_OBLIGATOIRE", "Indiquez l'exercice dont vous voulez les lignes.");
        }
        Perimetre visible = perimetre.courant();
        return ligneRepository.totauxParSection(input.exerciceId(), input.structureId(), input.elementId(),
                        input.natureId(), input.sourceId(), input.section(), visible.toutes(), visible.pourRequete())
                .stream()
                .map(r -> new TotalSectionOutput((SectionBudgetaire) r[0], (SensBudgetaire) r[1],
                        ((Number) r[2]).longValue(), ((Number) r[3]).longValue()))
                .sorted(Comparator.comparing(TotalSectionOutput::section).thenComparing(TotalSectionOutput::sens))
                .toList();
    }

    /** Fiche d'une ligne du périmètre, avec ses montants. */
    @Transactional(readOnly = true)
    public LigneBudgetaireOutput consulter(UUID id) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);
        LigneBudgetaireEntity ligne = trouver(id);
        exigerPerimetre(ligne);
        return sortie(ligne);
    }

    private void exigerPerimetre(LigneBudgetaireEntity ligne) {
        perimetre.exigerAcces(ligne.getStructureId(), "La ligne " + libelle(ligne));
    }

    /** Demandes en attente que l'appelant peut trancher (les siennes exclues), avec leur contenu. */
    @Transactional(readOnly = true)
    public PageRecord<DemandeBudgetaireOutput<LigneBudgetaireOutput>> demandesEnAttente(Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_LIGNE);
        return circuit.demandesEnAttente(TYPE, pageable, this::projeter);
    }

    /**
     * La ligne telle que la demande la laisserait, et telle qu'elle est. Une
     * suppression n'a pas de fiche proposée. Aucune règle n'est rejouée : elles
     * le seront à la validation.
     */
    private ProjectionDemande<LigneBudgetaireOutput> projeter(MakerCheckerRequestEntity demande) {
        DemandeLigneEvent charge = DemandeLigneEvent.depuisCharge(demande.getPayload());
        UUID ligneId = UUID.fromString(demande.getEntityPk());
        if (charge.operation() == OperationReferentiel.CREER) {
            return ProjectionDemande.creation(sortie(nouvelleLigne(demande, charge, ligneId)));
        }
        LigneBudgetaireEntity ligne = trouver(ligneId);
        if (charge.operation() == OperationReferentiel.SUPPRIMER) {
            return new ProjectionDemande<>(charge.operation(), charge.motif(), null, sortie(ligne));
        }
        LigneBudgetaireEntity projetee = ligne.toBuilder().build();
        reporter(projetee, charge);
        return new ProjectionDemande<>(charge.operation(), null, sortie(projetee), sortie(ligne));
    }

    // ─── Application d'une demande validée ──────────────────────────────────

    private void appliquer(MakerCheckerRequestEntity demande, String validateur) {
        DemandeLigneEvent charge = DemandeLigneEvent.depuisCharge(demande.getPayload());
        UUID ligneId = UUID.fromString(demande.getEntityPk());
        switch (charge.operation()) {
            case CREER -> creer(demande, charge, ligneId, validateur);
            case MODIFIER -> modifier(demande, charge, ligneId);
            case SUPPRIMER -> supprimer(demande, ligneId);
            default -> throw new IllegalStateException("Opération sans objet pour une ligne : " + charge.operation());
        }
    }

    private void creer(MakerCheckerRequestEntity demande, DemandeLigneEvent charge, UUID ligneId, String validateur) {
        // Un référentiel a pu être désactivé, l'exercice approuvé ou la ligne créée pendant la validation.
        controleCreation.exigerALaCreation(regle, new CreerLigneInput(charge.exerciceId(), charge.structureId(),
                charge.elementId(), charge.natureId(), charge.sourceId(), charge.creditInitial()));
        Dimensions d = dimensions(charge.exerciceId(), charge.structureId(), charge.elementId(),
                charge.natureId(), charge.sourceId());
        LigneBudgetaireEntity ligne = nouvelleLigne(demande, charge, ligneId);
        ligne.setValidePar(validateur);
        ligne.setValideLe(horloge.instant());
        try {
            ligneRepository.saveAndFlush(ligne);
        } catch (DataIntegrityViolationException e) {
            throw ligneExistante(d);
        }
        log.info("Lignes budgétaires : {} créée en {} (demande {}).", d.libelle(), d.exercice().getAnnee(),
                demande.getId());
    }

    private void modifier(MakerCheckerRequestEntity demande, DemandeLigneEvent charge, UUID ligneId) {
        LigneBudgetaireEntity ligne = trouver(ligneId);
        exigerEnPreparation(exerciceDe(ligne));
        creditValide(charge.creditInitial());
        sourceValide(natureDe(ligne), charge.sourceId(), ligne.getSourceId());
        reporter(ligne, charge);
        ligne.setModifiePar(demande.getMakerId());
        ligne.setModifieLe(horloge.instant());
        try {
            ligneRepository.saveAndFlush(ligne);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new ConflitMetierException("LIGNE_MODIFIEE_ENTRE_TEMPS",
                    "La ligne " + libelle(ligne) + " vient d'être modifiée : rechargez-la avant de décider.");
        }
        log.info("Lignes budgétaires : {} modifiée (demande {}).", libelle(ligne), demande.getId());
    }

    private void supprimer(MakerCheckerRequestEntity demande, UUID ligneId) {
        LigneBudgetaireEntity ligne = trouver(ligneId);
        exigerEnPreparation(exerciceDe(ligne));
        String libelle = libelle(ligne);
        exigerSansMouvement(ligne, libelle);
        ligneRepository.delete(ligne);
        ligneRepository.flush();
        log.info("Lignes budgétaires : {} supprimée (demande {}).", libelle, demande.getId());
    }

    /** Le régime transitoire engage avant l'ouverture des crédits (US-BUD-223) : ces lignes restent. */
    private void exigerSansMouvement(LigneBudgetaireEntity ligne, String libelle) {
        if (ligneRepository.aDesMouvements(ligne.getId())) {
            throw new ConflitMetierException("LIGNE_DEJA_ENGAGEE", "La ligne " + libelle
                    + " porte déjà des opérations du régime transitoire : elle ne se supprime plus.");
        }
    }

    /** La ligne que crée la demande, avant validation ; sert aussi à l'aperçu du valideur. */
    private static LigneBudgetaireEntity nouvelleLigne(MakerCheckerRequestEntity demande, DemandeLigneEvent charge,
                                                       UUID ligneId) {
        return LigneBudgetaireEntity.builder()
                .id(ligneId)
                .exerciceId(charge.exerciceId())
                .structureId(charge.structureId())
                .elementId(charge.elementId())
                .natureId(charge.natureId())
                .sourceId(charge.sourceId())
                .creditInitial(charge.creditInitial())
                .demandeCreationId(demande.getId())
                .creePar(demande.getMakerId())
                .creeLe(demande.getCreatedAt())
                .build();
    }

    /** Reporte une modification ; partagé par l'application et l'aperçu. */
    private static void reporter(LigneBudgetaireEntity ligne, DemandeLigneEvent charge) {
        ligne.setSourceId(charge.sourceId());
        ligne.setCreditInitial(charge.creditInitial());
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    /** L'exercice doit exister et être en préparation, sans approbation en attente. Aucune habilitation contrôlée. */
    public ExerciceBudgetaireEntity exerciceOuvert(UUID exerciceId) {
        ExerciceBudgetaireEntity exercice = exerciceRepository.findById(obligatoire(exerciceId, "EXERCICE_OBLIGATOIRE",
                        "Indiquez l'exercice de la ligne."))
                .orElseThrow(() -> new RequeteInvalideException("EXERCICE_INTROUVABLE",
                        "L'exercice désigné n'existe pas."));
        exigerEnPreparation(exercice);
        return exercice;
    }

    private StructureBudgetaireEntity structureActive(UUID structureId) {
        StructureBudgetaireEntity structure = structureRepository.findById(obligatoire(structureId,
                        "STRUCTURE_OBLIGATOIRE", "Indiquez la structure de la ligne."))
                .orElseThrow(() -> new RequeteInvalideException("STRUCTURE_INTROUVABLE",
                        "La structure désignée n'est pas une structure budgétaire."));
        if (!structure.isActif()) {
            UniteOrganisationnelleEntity unite = uniteRepository.findById(structure.getUniteId()).orElse(null);
            throw new ConflitMetierException("STRUCTURE_INACTIVE",
                    "La structure " + intitule(unite) + " est désactivée : elle ne reçoit plus de ligne.");
        }
        return structure;
    }

    /** L'élément doit exister, être actif et sans enfant actif : le crédit se porte au niveau le plus fin. */
    private ElementProgrammatiqueEntity elementTerminal(UUID elementId) {
        ElementProgrammatiqueEntity element = elementRepository.findById(obligatoire(elementId, "ELEMENT_OBLIGATOIRE",
                        "Indiquez l'élément de la nomenclature."))
                .orElseThrow(() -> new RequeteInvalideException("ELEMENT_INTROUVABLE",
                        "L'élément désigné n'existe pas dans la nomenclature."));
        if (!element.isActif()) {
            throw new ConflitMetierException("ELEMENT_INACTIF",
                    "L'élément " + element.getCode() + " est désactivé : il ne reçoit plus de ligne.");
        }
        if (elementRepository.existsByParentIdAndActifTrue(element.getId())) {
            throw new ConflitMetierException("ELEMENT_NON_TERMINAL",
                    "L'élément " + element.getCode() + " se détaille en éléments plus fins : "
                            + "rattachez la ligne à l'un d'eux.");
        }
        return element;
    }

    /**
     * Même critère que l'import du plan (ELEMENT_RETIRE_UTILISE) : un élément
     * retiré pendant ou avant l'exercice ne le budgète pas (US-BUD-106).
     */
    private static void refuserElementRetire(ExerciceBudgetaireEntity exercice, ElementProgrammatiqueEntity element) {
        if (element.getRetraitPrevuLe() != null && element.getRetraitPrevuLe().getYear() <= exercice.getAnnee()) {
            throw new ConflitMetierException("ELEMENT_RETIRE",
                    "L'élément " + element.getCode() + " sera retiré du plan de codification le "
                            + DateTimeFormatter.ofPattern("dd/MM/yyyy").format(element.getRetraitPrevuLe())
                            + " : il ne reçoit plus de ligne pour l'exercice " + exercice.getAnnee() + ".");
        }
    }

    private NatureBudgetaireEntity natureActive(UUID natureId) {
        NatureBudgetaireEntity nature = natureRepository.findById(obligatoire(natureId, "NATURE_OBLIGATOIRE",
                        "Indiquez la nature de la ligne."))
                .orElseThrow(() -> new RequeteInvalideException("NATURE_INTROUVABLE", "La nature désignée n'existe pas."));
        if (!nature.isActif()) {
            throw new ConflitMetierException("NATURE_INACTIVE",
                    "La nature " + nature.getCode() + " est désactivée : elle ne reçoit plus de ligne.");
        }
        return nature;
    }

    /** Source désignée sans nature valable : seule son existence se contrôle. */
    private void sourceExistante(UUID sourceId) {
        if (!sourceRepository.existsById(sourceId)) {
            throw new RequeteInvalideException("SOURCE_INTROUVABLE", "La source de financement désignée n'existe pas.");
        }
    }

    /** Les dimensions d'une ligne déjà contrôlée, pour ses messages : une dimension absente reste vide. */
    private Dimensions dimensions(UUID exerciceId, UUID structureId, UUID elementId, UUID natureId, UUID sourceId) {
        StructureBudgetaireEntity structure = structureRepository.findById(structureId).orElse(null);
        return new Dimensions(exerciceRepository.findById(exerciceId).orElse(null), structure,
                structure == null ? null : uniteRepository.findById(structure.getUniteId()).orElse(null),
                elementRepository.findById(elementId).orElse(null), natureRepository.findById(natureId).orElse(null),
                sourceId == null ? null : sourceRepository.findById(sourceId).orElse(null));
    }

    /**
     * Pour une structure et un exercice, un crédit se porte sur un élément ou
     * sur ses subdivisions, pas sur les deux. Le cas se présente quand un
     * élément déjà budgété est détaillé ensuite, ou l'inverse.
     */
    private void controlerBranche(Dimensions d) {
        Set<UUID> branche = new HashSet<>(this.branche.ascendants(d.element()));
        branche.addAll(this.branche.descendants(d.element().getId()));
        if (!branche.isEmpty() && ligneRepository.existsByExerciceIdAndStructureIdAndElementIdIn(
                d.exercice().getId(), d.structure().getId(), branche)) {
            throw new ConflitMetierException("BRANCHE_DEJA_BUDGETEE",
                    "La structure " + intitule(d.unite()) + " a déjà une ligne " + d.exercice().getAnnee()
                            + " sur un élément au-dessus ou au-dessous de " + d.element().getCode()
                            + " : un crédit se porte sur un élément ou sur ses subdivisions, pas sur les deux.");
        }
    }

    /**
     * Une ligne ne change que pendant la préparation. Approuvé par le CA, le
     * budget est figé ; exécutoire, il ne bouge que par réallocation.
     *
     * <p>
     * Il est figé dès que l'approbation est soumise (US-BUD-102) : le
     * validateur doit approuver le budget que le CA a voté, pas un budget
     * modifié entre-temps. Une demande sur une ligne soumise avant l'approbation
     * est donc refusée à sa validation tant que celle-ci attend.
     * </p>
     */
    private void exigerEnPreparation(ExerciceBudgetaireEntity exercice) {
        Integer annee = exercice.getAnnee();
        String message = switch (exercice.getEtat()) {
            case EN_PREPARATION -> null;
            case APPROUVE_CA -> "Le budget " + annee
                    + " est approuvé par le Conseil d'Administration : ses lignes ne changent plus.";
            case EXECUTOIRE -> "Le budget " + annee
                    + " est exécutoire : seule une réallocation modifie un crédit exécutoire.";
            case CLOS -> "L'exercice " + annee + " est clos : ses lignes ne changent plus.";
        };
        if (message != null) {
            throw new ConflitMetierException("BUDGET_VERROUILLE", message);
        }
        if (circuit.demandeEnAttente(MakerCheckerEntityName.BUDGET_EXERCICE, exercice.getId())) {
            throw new ConflitMetierException("BUDGET_EN_APPROBATION", "L'approbation du budget " + annee
                    + " par le Conseil d'Administration attend sa validation : ses lignes ne changent plus,"
                    + " sauf si elle est rejetée.");
        }
    }

    /**
     * Une dépense dit d'où viennent ses fonds (H-30) ; une recette n'est pas
     * financée, sa source est facultative. Une source nouvelle doit être
     * active ; celle déjà portée par la ligne reste acceptée.
     */
    private SourceFinancementEntity sourceValide(NatureBudgetaireEntity nature, UUID sourceId, UUID sourceActuelle) {
        if (sourceId == null) {
            if (nature.getSens() == SensBudgetaire.DEPENSE) {
                throw new RequeteInvalideException("SOURCE_OBLIGATOIRE",
                        "Indiquez la source de financement : la nature " + nature.getCode() + " est une dépense.");
            }
            return null;
        }
        SourceFinancementEntity source = sourceRepository.findById(sourceId)
                .orElseThrow(() -> new RequeteInvalideException("SOURCE_INTROUVABLE",
                        "La source de financement désignée n'existe pas."));
        if (!source.isActif() && !sourceId.equals(sourceActuelle)) {
            throw new ConflitMetierException("SOURCE_INACTIVE",
                    "La source " + source.getCode() + " est désactivée : elle ne finance plus de nouvelle ligne.");
        }
        return source;
    }

    /** Les crédits sont des entiers positifs ou nuls, en FCFA. */
    private static long creditValide(Long credit) {
        if (credit == null) {
            throw new RequeteInvalideException("CREDIT_OBLIGATOIRE", "Indiquez le crédit de la ligne.");
        }
        if (credit < 0 || credit > CREDIT_MAX) {
            throw new RequeteInvalideException("CREDIT_INVALIDE",
                    "Le crédit est un montant en FCFA, positif ou nul, inférieur à mille milliards.");
        }
        return credit;
    }

    private void refuserSiDemandeEnAttente(UUID ligneId, String libelle) {
        circuit.refuserSiDemandeEnAttente(TYPE, ligneId, "LIGNE_DEMANDE_EN_ATTENTE",
                "Une demande sur la ligne " + libelle + " attend déjà sa validation.");
    }

    /** Source et crédit en vigueur, que la demande change ou fait disparaître. */
    private static Map<String, Object> avant(LigneBudgetaireEntity ligne) {
        return DemandeLigneEvent.modification(ligne.getSourceId(), ligne.getCreditInitial()).versCharge();
    }

    private SubmissionOutput soumettre(UUID ligneId, String libelle, DemandeLigneEvent demande, Map<String, Object> avant) {
        UUID demandeId = circuit.soumettreChangement(TYPE, ligneId, demande.versCharge(), avant,
                demande.operation().typeMakerChecker());
        log.info("Lignes budgétaires : {} de {} soumise (demande {}).", demande.operation(), libelle, demandeId);
        return new SubmissionOutput(demandeId, ligneId);
    }

    private SubmissionOutput soumettre(UUID ligneId, String libelle, DemandeLigneEvent demande,
                                       SignalementDoublon doublon) {
        UUID demandeId = circuit.soumettre(TYPE, ligneId, demande.versCharge(), demande.operation().typeMakerChecker(),
                doublon);
        log.info("Lignes budgétaires : {} de {} soumise (demande {}).", demande.operation(), libelle, demandeId);
        return new SubmissionOutput(demandeId, ligneId);
    }

    // ─── Lecture des dimensions ─────────────────────────────────────────────

    private LigneBudgetaireEntity trouver(UUID id) {
        return ligneRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Aucune ligne budgétaire ne porte cet identifiant."));
    }

    private ExerciceBudgetaireEntity exerciceDe(LigneBudgetaireEntity ligne) {
        return exerciceRepository.findById(ligne.getExerciceId())
                .orElseThrow(() -> new IllegalStateException("Ligne " + ligne.getId() + " sans exercice"));
    }

    private NatureBudgetaireEntity natureDe(LigneBudgetaireEntity ligne) {
        return natureRepository.findById(ligne.getNatureId())
                .orElseThrow(() -> new IllegalStateException("Ligne " + ligne.getId() + " sans nature"));
    }

    /**
     * « Ranch de Ndokayo × P01-A01-01-T01 × 6043 », pour les messages d'un
     * autre composant du budget (refus du journal des mouvements). Aucune
     * habilitation : le libellé ne dit rien que l'appelant n'ait désigné.
     */
    @Transactional(readOnly = true)
    public String libelle(UUID ligneId) {
        return ligneRepository.findById(ligneId).map(this::libelle).orElse("?");
    }

    /** Libellé d'une ligne existante, pour les messages. */
    private String libelle(LigneBudgetaireEntity ligne) {
        UniteOrganisationnelleEntity unite = structureRepository.findById(ligne.getStructureId())
                .flatMap(s -> uniteRepository.findById(s.getUniteId())).orElse(null);
        return libelle(unite, elementRepository.findById(ligne.getElementId()).orElse(null),
                natureRepository.findById(ligne.getNatureId()).orElse(null));
    }

    private static String libelle(UniteOrganisationnelleEntity unite, ElementProgrammatiqueEntity element,
                                  NatureBudgetaireEntity nature) {
        return intitule(unite) + " × " + (element == null ? "?" : element.getCode())
                + " × " + (nature == null ? "?" : nature.getCode());
    }

    private static String intitule(UniteOrganisationnelleEntity unite) {
        return unite == null ? "?" : unite.getIntitule();
    }

    // ─── Sorties ────────────────────────────────────────────────────────────

    private LigneBudgetaireOutput sortie(LigneBudgetaireEntity ligne) {
        return sorties(List.of(ligne)).getFirst();
    }

    /** Sorties d'une page de lignes : chaque référentiel est lu une fois pour toute la page. */
    private List<LigneBudgetaireOutput> sorties(List<LigneBudgetaireEntity> lignes) {
        if (lignes.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExerciceBudgetaireEntity> exercices = parId(exerciceRepository.findAllById(
                ids(lignes, LigneBudgetaireEntity::getExerciceId)), ExerciceBudgetaireEntity::getId);
        Map<UUID, StructureBudgetaireEntity> structures = parId(structureRepository.findAllById(
                ids(lignes, LigneBudgetaireEntity::getStructureId)), StructureBudgetaireEntity::getId);
        Map<UUID, UniteOrganisationnelleEntity> unites = parId(uniteRepository.findAllById(
                ids(structures.values(), StructureBudgetaireEntity::getUniteId)), UniteOrganisationnelleEntity::getId);
        Map<UUID, ElementProgrammatiqueEntity> elements = parId(elementRepository.findAllById(
                ids(lignes, LigneBudgetaireEntity::getElementId)), ElementProgrammatiqueEntity::getId);
        Map<UUID, NatureBudgetaireEntity> natures = parId(natureRepository.findAllById(
                ids(lignes, LigneBudgetaireEntity::getNatureId)), NatureBudgetaireEntity::getId);
        Map<UUID, CompteEntity> comptes = parId(compteRepository.findAllById(
                ids(natures.values(), NatureBudgetaireEntity::getCompteId)), CompteEntity::getId);
        Map<UUID, SourceFinancementEntity> sources = parId(sourceRepository.findAllById(
                ids(lignes, LigneBudgetaireEntity::getSourceId)), SourceFinancementEntity::getId);
        Map<UUID, SituationLigneEntity> situations = parId(situationRepository.findAllById(
                ids(lignes, LigneBudgetaireEntity::getId)), SituationLigneEntity::getLigneId);

        return lignes.stream().map(l -> {
            ExerciceBudgetaireEntity x = exercices.get(l.getExerciceId());
            StructureBudgetaireEntity s = structures.get(l.getStructureId());
            UniteOrganisationnelleEntity u = s == null ? null : unites.get(s.getUniteId());
            ElementProgrammatiqueEntity e = elements.get(l.getElementId());
            NatureBudgetaireEntity n = natures.get(l.getNatureId());
            CompteEntity c = n == null ? null : comptes.get(n.getCompteId());
            SourceFinancementEntity src = l.getSourceId() == null ? null : sources.get(l.getSourceId());
            EtatExercice etat = x == null ? null : x.getEtat();
            SituationLigneEntity situation = situations.get(l.getId());
            SituationLigne m = situation == null ? SituationLigne.sansMouvement(l.getCreditInitial())
                    : situation.versSituation(l.getCreditInitial());
            boolean recette = n != null && n.getSens() == SensBudgetaire.RECETTE;
            long realise = situation == null ? 0 : situation.getRealise();
            return new LigneBudgetaireOutput(
                    l.getId(),
                    l.getExerciceId(), x == null ? null : x.getAnnee(), etat, etat == EtatExercice.EN_PREPARATION,
                    l.getStructureId(), u == null ? null : u.getCode(), u == null ? null : u.getIntitule(),
                    l.getElementId(), e == null ? null : e.getCode(), e == null ? null : e.getLibelle(),
                    e == null ? null : e.getNiveau(),
                    l.getNatureId(), n == null ? null : n.getCode(), n == null ? null : n.getLibelle(),
                    n == null ? null : n.getSection(), n == null ? null : n.getSens(),
                    n == null ? null : n.getCompteId(), c == null ? null : c.getCode(), c == null ? null : c.getIntitule(),
                    l.getSourceId(), src == null ? null : src.getCode(), src == null ? null : src.getLibelle(),
                    m.creditInitial(), m.creditOuvert(), m.misDeCote(), m.engage(), m.liquide(), m.paye(), m.disponible(),
                    realise, recette ? Taux.precis(realise, m.creditInitial()) : null,
                    recette && realise > m.creditInitial(),
                    l.getCreePar(), l.getCreeLe(), l.getValidePar(), l.getValideLe(), l.getModifiePar(), l.getModifieLe());
        }).toList();
    }

    private static <T> Set<UUID> ids(Collection<T> objets, Function<T, UUID> id) {
        return objets.stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    private static <T> Map<UUID, T> parId(Iterable<T> objets, Function<T, UUID> id) {
        Map<UUID, T> map = new HashMap<>();
        objets.forEach(o -> map.put(id.apply(o), o));
        return map;
    }

    private static UUID obligatoire(UUID id, String code, String message) {
        if (id == null) {
            throw new RequeteInvalideException(code, message);
        }
        return id;
    }

    private static String facultatif(String texte) {
        return texte == null || texte.isBlank() ? null : texte.strip();
    }

    private static ConflitMetierException ligneExistante(Dimensions d) {
        return new ConflitMetierException("LIGNE_EXISTANTE",
                "La ligne " + d.libelle() + " existe déjà"
                        + (d.exercice() == null ? "" : " en " + d.exercice().getAnnee()) + ".");
    }
}
