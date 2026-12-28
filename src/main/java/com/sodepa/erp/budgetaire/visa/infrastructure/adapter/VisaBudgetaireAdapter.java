package com.sodepa.erp.budgetaire.visa.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense.Prefixe;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.PiecesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiberationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.visa.application.VisasDesModules;
import com.sodepa.erp.budgetaire.visa.application.VisasDesModules.PieceAViser;
import com.sodepa.erp.budgetaire.visa.application.VisasDesModules.VisaPrononce;
import com.sodepa.erp.budgetaire.visa.application.inputs.DecisionVisaInput;
import com.sodepa.erp.budgetaire.visa.application.inputs.DemanderVisaInput;
import com.sodepa.erp.budgetaire.visa.application.inputs.ListerVisasInput;
import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.VisaBudgetaireEntity;
import com.sodepa.erp.budgetaire.visa.infrastructure.repo.VisaBudgetaireRepository;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.motifRecherche;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Visa budgétaire : atteste que le crédit existe et le met de côté
 * (US-BUD-201, US-BUD-202, RG-BUD-023).
 *
 * <p>
 * La demande et le visa sont deux personnes (RG-BUD-021) : la demande n'a donc
 * pas besoin d'un autre maker-checker. Le crédit est mis de côté au visa, pas à
 * la demande ; il le reste jusqu'au bon d'engagement ou à la libération, sans
 * limite de durée (H-19).
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VisaBudgetaireAdapter implements VisasDesModules {

    /** Demandes saisies dans le budget : TDR, fiches d'entretien, faute de module pour les porter. */
    public static final String MODULE_BUDGET = "BUDGET";
    private static final String TYPE_GED = "BUDGET_VISA";
    private static final Set<EtatVisa> EN_COURS = EnumSet.of(EtatVisa.A_VISER, EtatVisa.VISE, EtatVisa.CONSOMME);

    private final VisaBudgetaireRepository visaRepository;
    private final MoteurExecution moteur;
    private final LignesDepense lignes;
    private final NumerosDepense numeros;
    private final PiecesDepense pieces;
    private final DestinatairesBudget destinataires;
    private final PerimetreBudgetaire perimetre;
    private final ParametresEnVigueur parametres;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    // ─── Demande ────────────────────────────────────────────────────────────

    /** Demande le visa de TDR ou d'une fiche d'entretien. */
    @Transactional
    public VisaOutput demander(DemanderVisaInput input) {
        utilsService.hasPermission(Permissions.DEMANDER_BUDGET_VISA);

        TypeDepense type = input.typeDepense();
        if (type == null || !type.visaPrealable()) {
            throw new RequeteInvalideException("TYPE_SANS_VISA", "Ce type de dépense ne passe pas par un visa : "
                    + "établissez directement le bon d'engagement.");
        }
        if (type == TypeDepense.REPARATION_VEHICULE && input.usageVehicule() == null) {
            throw new RequeteInvalideException("USAGE_VEHICULE_OBLIGATOIRE",
                    "Précisez si le véhicule est de service ou commercial.");
        }
        if (input.document() == null || input.document().isEmpty()) {
            throw new RequeteInvalideException("PIECE_OBLIGATOIRE",
                    "Joignez la pièce à viser : demande, TDR ou fiche d'entretien.");
        }
        VisaBudgetaireEntity visa = creer(type, MODULE_BUDGET, null, input.referencePiece(), input.objet(),
                input.imputations(), moi());
        refuserPetitAchat(visa);
        refuserPieceDejaPresentee(visa);
        visa.setUsageVehicule(type == TypeDepense.REPARATION_VEHICULE ? input.usageVehicule() : null);
        DocumentGedEntity document = pieces.archiver(input.document(), TYPE_GED, visa.getId(), type.name(),
                "Pièce de la demande de visa " + visa.getNumero());
        visa.setDocumentId(document.getId());
        visa.setDocumentNom(document.getNomFichier());
        return enregistrerDemande(visa);
    }

    /** Sous le seuil des trois pro forma, un achat se règle par la caisse B : ni visa ni bon par achat (H-16). */
    private void refuserPetitAchat(VisaBudgetaireEntity visa) {
        if (visa.getTypeDepense() == TypeDepense.ACQUISITION
                && parametres.trancheAchat(BigDecimal.valueOf(visa.getMontant()), LocalDate.now(horloge))
                == TrancheAchat.SANS_COMMANDE) {
            throw new RequeteInvalideException("ACHAT_PAR_LA_CAISSE_B", "Un achat de " + fcfa(visa.getMontant())
                    + " se règle par la caisse B, sans visa ni bon d'engagement.");
        }
    }

    /** Une pièce ne met le crédit de côté qu'une fois : la saisir deux fois bloquerait le double (RG-BUD-031). */
    private void refuserPieceDejaPresentee(VisaBudgetaireEntity visa) {
        visaRepository.enCoursPour(visa.getExerciceId(), visa.getStructureId(), visa.getTypeDepense(),
                visa.getReferencePiece(), EN_COURS).stream().findFirst().ifPresent(autre -> {
                    throw new ConflitMetierException("PIECE_DEJA_PRESENTEE", "La pièce " + autre.getReferencePiece()
                            + " porte déjà la demande de visa " + autre.getNumero() + " : " + fcfa(autre.getMontant())
                            + ". Reprenez-la, ou donnez à celle-ci sa propre référence.",
                            Map.of("visaId", autre.getId(), "numero", autre.getNumero()));
                });
    }

    @Override
    @Transactional
    public UUID demanderPour(PieceAViser piece) {
        return visaRepository.findFirstByModuleOrigineAndPieceIdAndEtatIn(piece.module(), piece.pieceId(), EN_COURS)
                .map(VisaBudgetaireEntity::getId)
                .orElseGet(() -> enregistrerDemande(creer(TypeDepense.ACQUISITION, piece.module(), piece.pieceId(),
                        piece.reference(), piece.objet(),
                        List.of(new ImputationLigne(piece.ligneId(), piece.montant())),
                        piece.demandeur() == null ? moi() : piece.demandeur())).id());
    }

    private VisaBudgetaireEntity creer(TypeDepense type, String module, UUID pieceId, String reference, String objet,
                                       List<ImputationLigne> imputations, String demandeur) {
        String referencePiece = texte(reference, 100, "REFERENCE_OBLIGATOIRE", "Indiquez la référence de la pièce.");
        String objetDepense = texte(objet, 500, "OBJET_OBLIGATOIRE", "Indiquez l'objet de la dépense.");
        // Le module a contrôlé les siens : celui qui approuve un besoin n'a pas toujours vue sur ce budget.
        LignesDepense.Dossier dossier = pieceId == null ? lignes.controler(imputations)
                : lignes.controlerSansPerimetre(imputations);
        if (dossier.exercice().getEtat() == EtatExercice.CLOS) {
            throw new ConflitMetierException("EXERCICE_CLOS",
                    "L'exercice " + dossier.exercice().getAnnee() + " est clos : il n'accepte plus de dépense.");
        }
        return VisaBudgetaireEntity.builder()
                .id(UUID.randomUUID())
                .numero(numeros.suivant(Prefixe.VB, dossier.exercice(), dossier.structure().getId()))
                .exerciceId(dossier.exercice().getId())
                .structureId(dossier.structure().getId())
                .typeDepense(type)
                .moduleOrigine(module)
                .pieceId(pieceId)
                .referencePiece(referencePiece)
                .objet(objetDepense)
                .montant(ImputationLigne.total(imputations))
                .imputations(new ArrayList<>(imputations))
                .etat(EtatVisa.A_VISER)
                .demandeur(demandeur)
                .demandeLe(horloge.instant())
                .build();
    }

    private VisaOutput enregistrerDemande(VisaBudgetaireEntity visa) {
        visaRepository.saveAndFlush(visa);
        prevenir(destinataires.serviceEngagement(lignes.structure(visa.getStructureId())), "Visa budgétaire demandé",
                visa.getNumero() + " — " + visa.getObjet() + " : " + fcfa(visa.getMontant()) + " à viser.");
        log.info("Visa {} demandé pour {} FCFA ({} {}).", visa.getNumero(), visa.getMontant(),
                visa.getModuleOrigine(), visa.getReferencePiece());
        return sortie(visa);
    }

    // ─── Visa ───────────────────────────────────────────────────────────────

    /** Vise la demande : le crédit est mis de côté, ou le visa est refusé en 409 avec le disponible. */
    @Transactional
    public VisaOutput viser(UUID visaId) {
        utilsService.hasPermission(Permissions.VISER_BUDGET);

        VisaBudgetaireEntity visa = accessible(visaId);
        exigerEtat(visa, EtatVisa.A_VISER, "n'attend plus de visa");
        exigerAutrePersonne(visa, "la viser");
        moteur.executer(DemandeOperation.miseDeCote(new OperationInput(visa.cle(), piece(visa), null,
                ImputationLigne.pourLeJournal(visa.getImputations())))).exigerAcceptee();
        visa.setEtat(EtatVisa.VISE);
        visa.setVisePar(moi());
        visa.setViseLe(horloge.instant());
        prononcer(visa, true);
        prevenir(DestinatairesBudget.compte(visa.getDemandeur()), "Visa budgétaire accordé", visa.getNumero() + " — "
                + visa.getObjet() + " : " + fcfa(visa.getMontant()) + " mis de côté.");
        if (visa.getTypeDepense().autorisationDg()) {
            prevenir(destinataires.postes(DestinatairesBudget.POSTE_DG), "Dépense à autoriser", visa.getNumero()
                    + " — " + visa.getObjet() + " : " + fcfa(visa.getMontant()) + ".");
        }
        log.info("Visa {} accordé.", visa.getNumero());
        return enregistrer(visa);
    }

    /** Refuse le visa ; la demande est close, son auteur en présente une autre s'il la corrige. */
    @Transactional
    public VisaOutput refuser(DecisionVisaInput input) {
        utilsService.hasPermission(Permissions.VISER_BUDGET);

        VisaBudgetaireEntity visa = accessible(input.visaId());
        exigerEtat(visa, EtatVisa.A_VISER, "n'attend plus de visa");
        exigerAutrePersonne(visa, "la refuser");
        cloturer(visa, EtatVisa.REFUSE, input.motif());
        prevenir(DestinatairesBudget.compte(visa.getDemandeur()), "Visa budgétaire refusé",
                visa.getNumero() + " — " + visa.getObjet() + " : " + visa.getMotif());
        return enregistrer(visa);
    }

    /** Autorisation du DG, exigée avant d'engager une réparation ou une étude (F-BUD-015). */
    @Transactional
    public VisaOutput autoriser(UUID visaId) {
        utilsService.hasPermission(Permissions.AUTORISER_BUDGET_DEPENSE);

        VisaBudgetaireEntity visa = accessible(visaId);
        if (!visa.getTypeDepense().autorisationDg()) {
            throw new ConflitMetierException("AUTORISATION_SANS_OBJET", "Une dépense de type « "
                    + visa.getTypeDepense().libelle() + " » ne demande pas d'autorisation préalable du DG.");
        }
        exigerEtat(visa, EtatVisa.VISE, "n'est pas visée, ou est déjà engagée");
        if (visa.getAutorisePar() != null) {
            throw new ConflitMetierException("DEPENSE_DEJA_AUTORISEE", "Cette dépense est déjà autorisée.");
        }
        exigerAutrePersonne(visa, "l'autoriser");
        if (moi().equals(visa.getVisePar())) {
            throw new ConflitMetierException("DEUX_ETAPES_MEME_PERSONNE",
                    "Vous avez visé cette demande : une autre personne l'autorise (RG-BUD-035).");
        }
        visa.setAutorisePar(moi());
        visa.setAutoriseLe(horloge.instant());
        prevenir(destinataires.serviceEngagement(lignes.structure(visa.getStructureId())), "Dépense autorisée",
                visa.getNumero() + " — " + visa.getObjet() + " : le bon d'engagement peut être établi.");
        return enregistrer(visa);
    }

    // ─── Libération ─────────────────────────────────────────────────────────

    /**
     * Rend le crédit mis de côté, la demande étant abandonnée ou rejetée (US-BUD-202) :
     * par le service d'engagement, ou par l'ordonnateur qui rejette une demande de son unité.
     */
    @Transactional
    public VisaOutput liberer(DecisionVisaInput input) {
        utilsService.hasAnyPermission(Permissions.VISER_BUDGET, Permissions.SIGNER_BUDGET_ENGAGEMENT_UNITE);

        VisaBudgetaireEntity visa = accessible(input.visaId());
        exigerEtat(visa, EtatVisa.VISE, "n'a plus de crédit mis de côté");
        rendreLeCredit(visa, input.motif());
        prevenir(DestinatairesBudget.compte(visa.getDemandeur()), "Crédit libéré",
                visa.getNumero() + " — " + visa.getObjet() + " : " + visa.getMotif());
        return enregistrer(visa);
    }

    /** L'auteur retire sa demande ; visée, elle rend son crédit. */
    @Transactional
    public VisaOutput abandonner(DecisionVisaInput input) {
        utilsService.hasPermission(Permissions.DEMANDER_BUDGET_VISA);

        VisaBudgetaireEntity visa = accessible(input.visaId());
        if (!moi().equals(visa.getDemandeur())) {
            throw new ConflitMetierException("DEMANDE_D_UN_AUTRE",
                    "Seul son auteur abandonne une demande ; le service du budget peut en libérer le crédit.");
        }
        retirer(visa, input.motif());
        return enregistrer(visa);
    }

    @Override
    @Transactional
    public void abandonnerPiece(String module, UUID pieceId, String motif) {
        visaRepository.findFirstByModuleOrigineAndPieceIdAndEtatIn(module, pieceId,
                EnumSet.of(EtatVisa.A_VISER, EtatVisa.VISE)).ifPresent(visa -> {
                    retirer(visa, motif);
                    visaRepository.saveAndFlush(visa);
                });
    }

    private void retirer(VisaBudgetaireEntity visa, String motif) {
        switch (visa.getEtat()) {
            case A_VISER -> cloturer(visa, EtatVisa.ABANDONNE, motif);
            case VISE -> rendreLeCredit(visa, motif);
            default -> throw refusEtat(visa, "ne s'abandonne plus");
        }
    }

    private void rendreLeCredit(VisaBudgetaireEntity visa, String motif) {
        String motifRetenu = motif(motif);
        moteur.executer(DemandeOperation.liberation(new LiberationInput("LIBERATION:" + visa.getId(), piece(visa),
                null, visa.cle()))).exigerAcceptee();
        cloturer(visa, EtatVisa.LIBERE, motifRetenu);
        log.info("Visa {} libéré : {} FCFA rendus.", visa.getNumero(), visa.getMontant());
    }

    // ─── Consultation ───────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public PageRecord<VisaOutput> lister(ListerVisasInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_VISA_INFO);

        Perimetre portee = perimetre.courant();
        boolean anciennes = input.plusDeJours() != null;
        Instant avantLe = anciennes ? horloge.instant().minus(Duration.ofDays(Math.max(0, input.plusDeJours())))
                : horloge.instant().plus(Duration.ofDays(1));
        Set<EtatVisa> etats = anciennes ? EnumSet.of(EtatVisa.VISE)
                : input.etat() == null ? EnumSet.allOf(EtatVisa.class) : EnumSet.of(input.etat());
        Pageable page = CircuitReferentielBudgetaire.page(input.pageable(),
                anciennes ? Sort.by("viseLe") : Sort.by(Sort.Direction.DESC, "demandeLe"));
        Page<VisaBudgetaireEntity> resultat = visaRepository.rechercher(input.exerciceId(), input.structureId(),
                input.typeDepense(), etats, avantLe, motifRecherche(input.texte()), portee.toutes(),
                portee.pourRequete(), page);
        Map<UUID, VisaOutput> parId = sorties(resultat.getContent()).stream()
                .collect(Collectors.toMap(VisaOutput::id, Function.identity()));
        return CircuitReferentielBudgetaire.versPageRecord(resultat.map(v -> parId.get(v.getId())));
    }

    @Transactional(readOnly = true)
    public VisaOutput consulter(UUID visaId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_VISA_INFO);
        return sortie(accessible(visaId));
    }

    /** Pièce jointe à la demande. */
    @Transactional(readOnly = true)
    public FichierExport document(UUID visaId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_VISA_INFO);

        VisaBudgetaireEntity visa = accessible(visaId);
        if (visa.getDocumentId() == null) {
            throw new RessourceIntrouvableException("Cette demande n'a pas de pièce jointe dans le budget.");
        }
        return pieces.lire(visa.getDocumentId());
    }

    // ─── Bon d'engagement ───────────────────────────────────────────────────

    /**
     * Visa qu'un bon d'engagement va consommer : accordé, et autorisé par le DG
     * quand la dépense l'exige.
     *
     * <p>
     * Changer un montant, c'est annuler le bon et en établir un autre (H-10) :
     * le visa dont le bon est annulé resert donc, sans nouvelle demande. Son
     * crédit n'est plus mis de côté, le nouveau bon le prend sur le disponible.
     * </p>
     *
     * @param annule dit si le bon d'engagement donné est annulé
     */
    public VisaBudgetaireEntity aEngager(UUID visaId, Predicate<UUID> annule) {
        VisaBudgetaireEntity visa = accessible(visaId);
        if (visa.getEtat() != EtatVisa.CONSOMME || !annule.test(visa.getEngagementId())) {
            exigerEtat(visa, EtatVisa.VISE, "n'est pas visée, ou est déjà engagée");
        }
        if (visa.getTypeDepense().autorisationDg() && visa.getAutorisePar() == null) {
            throw new ConflitMetierException("AUTORISATION_DG_REQUISE",
                    "Le Directeur Général doit autoriser cette dépense avant l'établissement du bon d'engagement.");
        }
        return visa;
    }

    /** Le bon d'engagement a remplacé la mise de côté. */
    public void consommer(VisaBudgetaireEntity visa, UUID engagementId) {
        visa.setEtat(EtatVisa.CONSOMME);
        visa.setEngagementId(engagementId);
        visaRepository.saveAndFlush(visa);
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    private VisaBudgetaireEntity accessible(UUID visaId) {
        VisaBudgetaireEntity visa = visaRepository.findById(visaId)
                .orElseThrow(() -> new RessourceIntrouvableException("Cette demande de visa n'existe pas."));
        perimetre.exigerAcces(visa.getStructureId(), "La demande " + visa.getNumero());
        return visa;
    }

    private static void exigerEtat(VisaBudgetaireEntity visa, EtatVisa attendu, String sinon) {
        if (visa.getEtat() != attendu) {
            throw refusEtat(visa, sinon);
        }
    }

    private static ConflitMetierException refusEtat(VisaBudgetaireEntity visa, String sinon) {
        return new ConflitMetierException("ETAT_VISA", "La demande " + visa.getNumero() + " " + sinon + ".",
                Map.of("etat", visa.getEtat()));
    }

    /** Règle des quatre yeux (RG-BUD-021). */
    private void exigerAutrePersonne(VisaBudgetaireEntity visa, String action) {
        if (moi().equals(visa.getDemandeur())) {
            throw new ConflitMetierException("VISA_PAR_SON_AUTEUR", "Vous êtes l'auteur de la demande "
                    + visa.getNumero() + " : une autre personne doit " + action + " (règle des quatre yeux).");
        }
    }

    private void cloturer(VisaBudgetaireEntity visa, EtatVisa etat, String motif) {
        visa.setMotif(motif(motif));
        visa.setEtat(etat);
        visa.setCloturePar(moi());
        visa.setClotureLe(horloge.instant());
        prononcer(visa, false);
    }

    /** Le module de la pièce suit la décision (US-BUD-241). */
    private void prononcer(VisaBudgetaireEntity visa, boolean accorde) {
        if (visa.getPieceId() != null) {
            evenements.publishEvent(new VisaPrononce(visa.getModuleOrigine(), visa.getPieceId(), visa.getId(),
                    visa.getNumero(), accorde, visa.getMotif()));
        }
    }

    private void prevenir(Set<UUID> comptes, String titre, String message) {
        if (!comptes.isEmpty()) {
            evenements.publishEvent(new MessageBudget(comptes, titre, message));
        }
    }

    private VisaOutput enregistrer(VisaBudgetaireEntity visa) {
        try {
            return sortie(visaRepository.saveAndFlush(visa));
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new ConflitMetierException("VISA_MODIFIE_ENTRE_TEMPS",
                    "La demande " + visa.getNumero() + " vient de changer : rechargez-la.");
        }
    }

    private static PieceOrigine piece(VisaBudgetaireEntity visa) {
        return new PieceOrigine(visa.getModuleOrigine(), "VISA", visa.getNumero());
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }

    private static String motif(String motif) {
        return texte(motif, 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif.");
    }

    // ─── Sorties ────────────────────────────────────────────────────────────

    private VisaOutput sortie(VisaBudgetaireEntity visa) {
        return sorties(List.of(visa)).getFirst();
    }

    private List<VisaOutput> sorties(List<VisaBudgetaireEntity> visas) {
        LignesDepense.Descriptions descriptions = lignes.decrire(visas.stream()
                .flatMap(v -> v.getImputations().stream()).map(ImputationLigne::ligneId).collect(Collectors.toSet()));
        Map<UUID, String> structures = lignes.structures(visas.stream().map(VisaBudgetaireEntity::getStructureId)
                .collect(Collectors.toSet()));
        Map<UUID, Integer> annees = lignes.annees(visas.stream().map(VisaBudgetaireEntity::getExerciceId)
                .collect(Collectors.toSet()));
        NomsActeurs noms = circuit.noms(visas.stream().flatMap(v -> Stream.of(v.getDemandeur(), v.getVisePar(),
                v.getAutorisePar(), v.getCloturePar())));
        return visas.stream().map(v -> new VisaOutput(v.getId(), v.getNumero(), v.getExerciceId(),
                annees.getOrDefault(v.getExerciceId(), 0), v.getStructureId(), structures.get(v.getStructureId()),
                v.getTypeDepense(), v.getTypeDepense().libelle(), v.getModuleOrigine(), v.getReferencePiece(),
                v.getPieceId(), v.getObjet(), v.getMontant(), descriptions.de(v.getImputations()),
                v.getUsageVehicule(), v.getUsageVehicule() == null ? null : v.getUsageVehicule().initiateur(),
                v.getDocumentNom(), v.getEtat(), v.getDemandeur(), noms.de(v.getDemandeur()), v.getDemandeLe(),
                noms.de(v.getVisePar()), v.getViseLe(), v.getEtat() != EtatVisa.VISE ? null
                        : Duration.between(v.getViseLe(), horloge.instant()).toDays(),
                v.getEtat() == EtatVisa.VISE && v.getTypeDepense().autorisationDg() && v.getAutorisePar() == null,
                noms.de(v.getAutorisePar()), v.getAutoriseLe(), noms.de(v.getCloturePar()), v.getClotureLe(),
                v.getMotif(), v.getEngagementId())).toList();
    }
}
