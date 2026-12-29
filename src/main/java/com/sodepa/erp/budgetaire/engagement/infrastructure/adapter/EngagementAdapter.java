package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.PiecesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ControlerEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.CorrigerEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.EtablirEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.JoindrePieceInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerEngagementsInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.PieceEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.RegleEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.RepriseInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.PieceExigeeOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.RegleEngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.RepriseOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.ControleEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PieceEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PropositionEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.RepriseEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.ControleEngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.PieceEngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.RepriseEngagementRepository;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.VisaBudgetaireEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.motifRecherche;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Établissement et préparation des bons d'engagement par le service du budget
 * ou le CSAFC d'une unité (US-BUD-203 à US-BUD-206, US-BUD-212).
 *
 * <p>
 * Un bon établi se complète (pièces, contrôle a priori) puis se transmet : c'est
 * la première étape du circuit. Son montant et ses lignes ne changent pas ; une
 * erreur de montant s'annule et se refait (H-10).
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EngagementAdapter {

    /** Types qui ont leur propre écran, avec leurs règles. */
    private static final Set<TypeDepense> AILLEURS = EnumSet.of(TypeDepense.PAIE, TypeDepense.CAISSE_B);

    private final EngagementRepository engagementRepository;
    private final PieceEngagementRepository pieceRepository;
    private final ControleEngagementRepository controleRepository;
    private final RepriseEngagementRepository repriseRepository;
    private final EtablissementEngagement etablissement;
    private final DossierEngagement dossiers;
    private final ReglesEngagement regles;
    private final CircuitSignatureEngagement signatures;
    private final VisaBudgetaireAdapter visas;
    private final PropositionEngagementAdapter propositions;
    private final LignesDepense lignes;
    private final PiecesDepense pieces;
    private final PerimetreBudgetaire perimetre;
    private final UtilsService utilsService;
    private final Clock horloge;

    // ─── Établissement ──────────────────────────────────────────────────────

    @Transactional
    public EngagementDetailOutput etablir(EtablirEngagementInput input) {
        utilsService.hasPermission(Permissions.ETABLIR_BUDGET_ENGAGEMENT);

        if (input.propositionId() != null) {
            return dossiers.detail(depuisUneProposition(input));
        }
        if (input.visaId() != null) {
            return dossiers.detail(depuisLeVisa(input, null));
        }
        return dossiers.detail(input.repriseId() != null ? depuisUneReprise(input) : sansVisa(input, null));
    }

    /** Commande attribuée : le montant, le fournisseur et le visa viennent du dossier d'achat (US-BUD-242). */
    private EngagementEntity depuisUneProposition(EtablirEngagementInput input) {
        PropositionEngagementEntity p = propositions.aEtablir(input.propositionId());
        List<ImputationLigne> imputations = input.imputations() == null || input.imputations().isEmpty()
                ? List.of(new ImputationLigne(p.getLigneId(), p.getMontant())) : input.imputations();
        if (ImputationLigne.total(imputations) != p.getMontant()) {
            throw new RequeteInvalideException("MONTANT_ATTRIBUE", "Le dossier " + p.getReference()
                    + " est attribué pour " + fcfa(p.getMontant()) + " : engagez ce montant.");
        }
        EtablirEngagementInput complete = new EtablirEngagementInput(p.getVisaId(),
                p.getVisaId() == null ? TypeDepense.MARCHE : null, p.getReference(), p.getObjet(), p.getBeneficiaire(),
                p.getFournisseurId(), imputations, null, null, null, p.getId(), input.document());
        EngagementEntity be = p.getVisaId() == null ? sansVisa(complete, p) : depuisLeVisa(complete, p);
        propositions.etablie(p, be.getId());
        return be;
    }

    /** L'engagement remplace la mise de côté : l'écart avec l'estimation revient au disponible, ou s'y prend. */
    private EngagementEntity depuisLeVisa(EtablirEngagementInput input, PropositionEngagementEntity attribuee) {
        VisaBudgetaireEntity visa = visas.aEngager(input.visaId(), id -> engagementRepository.findById(id)
                .filter(b -> b.getEtat() == EtatEngagement.ANNULE).isPresent());
        if (attribuee == null && visa.getPieceId() != null) {
            throw new ConflitMetierException("COMMANDE_A_ATTRIBUER", "Le visa " + visa.getNumero()
                    + " vient d'une demande d'achat : son bon s'établit une fois la commande attribuée.");
        }
        Set<UUID> visees = visa.getImputations().stream().map(ImputationLigne::ligneId).collect(Collectors.toSet());
        if (input.imputations() != null
                && !visees.containsAll(input.imputations().stream().map(ImputationLigne::ligneId).toList())) {
            throw new ConflitMetierException("LIGNE_HORS_VISA", "Le visa " + visa.getNumero()
                    + " n'atteste pas le crédit de toutes ces lignes : engagez sur les lignes visées.");
        }
        EngagementEntity be = etablissement.etablir(EtablissementEngagement.Nouveau.builder()
                .type(visa.getTypeDepense())
                .reference(attribuee == null ? visa.getReferencePiece() : attribuee.getReference())
                .objet(input.objet() == null || input.objet().isBlank() ? visa.getObjet() : input.objet())
                .beneficiaire(input.beneficiaire())
                .fournisseurId(input.fournisseurId())
                .imputations(input.imputations())
                .visaId(visa.getId())
                .cleVisa(visa.getEtat() == EtatVisa.VISE ? visa.cle() : null)
                .dossierModule(attribuee == null ? null : attribuee.getModule())
                .dossierId(attribuee == null ? null : attribuee.getDossierId())
                .build());
        visas.consommer(visa, be.getId());
        if (visa.getDocumentId() != null) {
            etablissement.joindre(be, pieceDuVisa(visa.getTypeDepense()), visa.getDocumentId(), visa.getDocumentNom());
        }
        return be;
    }

    private static TypePiece pieceDuVisa(TypeDepense type) {
        return switch (type) {
            case MISSION, ETUDE -> TypePiece.TDR;
            case REPARATION_VEHICULE -> TypePiece.FICHE_ENTRETIEN;
            default -> TypePiece.DEMANDE_ACQUISITION;
        };
    }

    /** Contrat, bail, décision, TDR… : la pièce qui oblige la SODEPA est jointe dès l'établissement (US-BUD-204). */
    private EngagementEntity sansVisa(EtablirEngagementInput input, PropositionEngagementEntity attribuee) {
        TypeDepense type = input.typeDepense();
        if (type == null) {
            throw new RequeteInvalideException("TYPE_OBLIGATOIRE", "Choisissez le type de la dépense.");
        }
        if (type.visaPrealable()) {
            throw new RequeteInvalideException("VISA_OBLIGATOIRE", "Une dépense de type « " + type.libelle()
                    + " » s'engage à partir de sa demande visée.");
        }
        if (AILLEURS.contains(type)) {
            throw new RequeteInvalideException("TYPE_RESERVE", "La paie et la caisse B s'engagent depuis leur écran.");
        }
        if (input.document() == null || input.document().isEmpty()) {
            throw new RequeteInvalideException("PIECE_OBLIGATOIRE",
                    "Joignez la pièce d'origine : contrat, bail, décision ou TDR.");
        }
        long montant = input.imputations() == null ? 0 : ImputationLigne.total(input.imputations());
        if (type == TypeDepense.MARCHE) {
            controlerMarche(input, montant);
        } else if (input.montantContrat() != null || input.reprises() != null && !input.reprises().isEmpty()) {
            throw new RequeteInvalideException("REPRISE_SANS_MARCHE",
                    "Seul un marché ou une lettre commande s'étale sur plusieurs exercices.");
        }
        if (attribuee == null) {
            refuserPieceDejaEngagee(type, input, montant);
        }
        EngagementEntity be = etablissement.etablir(EtablissementEngagement.Nouveau.builder()
                .type(type).reference(input.referencePiece()).objet(input.objet())
                .beneficiaire(input.beneficiaire()).fournisseurId(input.fournisseurId())
                .imputations(input.imputations()).montantContrat(input.montantContrat()).reprises(input.reprises())
                .dossierModule(attribuee == null ? null : attribuee.getModule())
                .dossierId(attribuee == null ? null : attribuee.getDossierId())
                .build());
        etablissement.joindre(be, ReglesEngagement.piecesDe(be).getFirst().type(), input.document());
        return be;
    }

    /**
     * Même pièce, même montant : c'est une double saisie, qui engagerait deux
     * fois la même dépense. Une autre échéance du même contrat se distingue par sa référence.
     */
    private void refuserPieceDejaEngagee(TypeDepense type, EtablirEngagementInput input, long montant) {
        if (input.referencePiece() == null || input.imputations() == null || input.imputations().isEmpty()) {
            return;
        }
        LignesDepense.Dossier dossier = lignes.controler(input.imputations());
        engagementRepository.dejaEngages(dossier.exercice().getId(), dossier.structure().getId(), type,
                input.referencePiece().trim(), montant).stream().findFirst().ifPresent(autre -> {
                    throw new ConflitMetierException("PIECE_DEJA_ENGAGEE", "La pièce " + autre.getReferencePiece()
                            + " porte déjà le bon " + autre.getNumero() + ", du même montant. S'il s'agit d'une autre"
                            + " échéance, précisez-la dans la référence, par exemple « " + autre.getReferencePiece()
                            + " / mars ».", Map.of("engagementId", autre.getId(), "numero", autre.getNumero()));
                });
    }

    /** La tranche de l'exercice et celles des suivants font le contrat entier (H-11). */
    private void controlerMarche(EtablirEngagementInput input, long montant) {
        List<RepriseInput> reprises = input.reprises() == null ? List.of() : input.reprises();
        long contrat = input.montantContrat() == null ? montant : input.montantContrat();
        TrancheAchat tranche = regles.tranche(contrat, LocalDate.now(horloge));
        if (tranche != TrancheAchat.LETTRE_COMMANDE && tranche != TrancheAchat.MARCHE) {
            throw new RequeteInvalideException("MONTANT_SOUS_LA_LETTRE_COMMANDE", "Un contrat de " + fcfa(contrat)
                    + " ne relève ni d'une lettre commande ni d'un marché.");
        }
        long suivantes = reprises.stream().mapToLong(RepriseInput::montant).sum();
        if (montant + suivantes != contrat) {
            throw new RequeteInvalideException("TRANCHES_DU_MARCHE", "Les tranches (" + fcfa(montant + suivantes)
                    + ") ne font pas le montant du contrat (" + fcfa(contrat) + ").");
        }
        if (reprises.isEmpty()) {
            return;
        }
        int annee = lignes.controler(input.imputations()).exercice().getAnnee();
        Set<Integer> annees = reprises.stream().map(RepriseInput::annee).collect(Collectors.toSet());
        if (annees.size() != reprises.size() || annees.stream().anyMatch(a -> a <= annee)
                || reprises.stream().anyMatch(r -> r.montant() <= 0)) {
            throw new RequeteInvalideException("TRANCHES_DU_MARCHE",
                    "Chaque tranche à reprendre porte un montant et une année distincte, après " + annee + ".");
        }
    }

    /** Tranche d'un marché signé une année antérieure : elle garde son contrat, son bénéficiaire et sa pièce. */
    private EngagementEntity depuisUneReprise(EtablirEngagementInput input) {
        RepriseEngagementEntity reprise = repriseRepository.findById(input.repriseId())
                .orElseThrow(() -> new RessourceIntrouvableException("Cette tranche de marché n'existe pas."));
        EngagementEntity marche = dossiers.aModifier(reprise.getEngagementId());
        if (reprise.getReprisParId() != null) {
            throw new ConflitMetierException("TRANCHE_DEJA_REPRISE", "Cette tranche du marché est déjà engagée.");
        }
        LignesDepense.Dossier dossier = lignes.controler(input.imputations());
        if (!reprise.getAnnee().equals(dossier.exercice().getAnnee())
                || !reprise.getMontant().equals(ImputationLigne.total(input.imputations()))) {
            throw new RequeteInvalideException("TRANCHES_DU_MARCHE", "La tranche à reprendre est de "
                    + fcfa(reprise.getMontant()) + ", sur des lignes de " + reprise.getAnnee() + ".");
        }
        EngagementEntity be = etablissement.etablir(EtablissementEngagement.Nouveau.builder()
                .type(marche.getTypeDepense()).reference(marche.getReferencePiece()).objet(marche.getObjet())
                .beneficiaire(marche.getBeneficiaire()).fournisseurId(marche.getFournisseurId())
                .imputations(input.imputations())
                .montantContrat(marche.getMontantContrat())
                .dossierModule(marche.getDossierModule()).dossierId(marche.getDossierId()).build());
        reprise.setReprisParId(be.getId());
        pieceRepository.findByEngagementIdOrderByDeposeLe(marche.getId()).stream()
                .filter(p -> p.getType() == TypePiece.CONTRAT)
                .forEach(p -> etablissement.joindre(be, p.getType(), p.getDocumentId(), p.getNom()));
        return be;
    }

    // ─── Préparation du dossier ─────────────────────────────────────────────

    @Transactional
    public EngagementDetailOutput corriger(CorrigerEngagementInput input) {
        utilsService.hasPermission(Permissions.ETABLIR_BUDGET_ENGAGEMENT);

        EngagementEntity be = aPreparer(input.engagementId());
        be.setObjet(texte(input.objet(), 500, "OBJET_OBLIGATOIRE", "Indiquez l'objet de la dépense."));
        be.setBeneficiaire(texte(input.beneficiaire(), 255, "BENEFICIAIRE_OBLIGATOIRE", "Indiquez le bénéficiaire."));
        be.setFournisseurId(input.fournisseurId());
        return dossiers.detail(engagementRepository.saveAndFlush(be));
    }

    /** Joint une pièce ; une fois le bon signé, seul le bon signé à la main se joint encore (H-13). */
    @Transactional
    public EngagementDetailOutput joindrePiece(JoindrePieceInput input) {
        utilsService.hasPermission(Permissions.ETABLIR_BUDGET_ENGAGEMENT);

        if (input.type() == null) {
            throw new RequeteInvalideException("TYPE_PIECE_OBLIGATOIRE", "Indiquez de quelle pièce il s'agit.");
        }
        EngagementEntity be;
        if (input.type() == TypePiece.BON_SIGNE) {
            be = dossiers.aModifier(input.engagementId());
            if (be.getSigneLe() == null) {
                throw DossierEngagement.refusEtat(be, "n'est pas encore signé");
            }
        } else {
            be = aPreparer(input.engagementId());
        }
        etablissement.joindre(be, input.type(), input.document());
        return dossiers.detail(be);
    }

    /** Retire une pièce jointe par erreur ; la GED garde son document. */
    @Transactional
    public EngagementDetailOutput retirerPiece(PieceEngagementInput input) {
        utilsService.hasPermission(Permissions.ETABLIR_BUDGET_ENGAGEMENT);

        EngagementEntity be = aPreparer(input.engagementId());
        pieceRepository.delete(piece(be, input.pieceId()));
        pieceRepository.flush();
        return dossiers.detail(be);
    }

    /** Coche la liste de contrôle a priori ; chaque point garde qui l'a vérifié, et quand (US-BUD-206). */
    @Transactional
    public EngagementDetailOutput controler(ControlerEngagementInput input) {
        utilsService.hasPermission(Permissions.ETABLIR_BUDGET_ENGAGEMENT);

        EngagementEntity be = aPreparer(input.engagementId());
        Set<UUID> verifies = input.pointsVerifies() == null ? Set.of() : input.pointsVerifies();
        for (ControleEngagementEntity c : controleRepository.findByEngagementIdOrderByRang(be.getId())) {
            boolean verifie = verifies.contains(c.getId());
            if (verifie && c.getControlePar() == null) {
                c.setControlePar(moi());
                c.setControleLe(horloge.instant());
            } else if (!verifie) {
                c.setControlePar(null);
                c.setControleLe(null);
            }
        }
        controleRepository.flush();
        return dossiers.detail(be);
    }

    /** Transmet le bon à la signature : première étape du circuit, celle du service qui engage (H-12). */
    @Transactional
    public EngagementDetailOutput transmettre(UUID engagementId) {
        utilsService.hasPermission(Permissions.ETABLIR_BUDGET_ENGAGEMENT);

        EngagementEntity be = aPreparer(engagementId);
        List<String> obstacles = dossiers.obstacles(be);
        if (!obstacles.isEmpty()) {
            throw new ConflitMetierException("DOSSIER_INCOMPLET", "Le bon " + be.getNumero()
                    + " ne peut pas partir à la signature. " + String.join(" ; ", obstacles) + ".",
                    Map.of("obstacles", obstacles));
        }
        signatures.transmettre(be);
        return dossiers.detail(be);
    }

    private EngagementEntity aPreparer(UUID engagementId) {
        EngagementEntity be = dossiers.aModifier(engagementId);
        if (be.getEtat() != EtatEngagement.ETABLI) {
            throw DossierEngagement.refusEtat(be, "ne se modifie plus");
        }
        return be;
    }

    // ─── Consultation ───────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public PageRecord<EngagementOutput> lister(ListerEngagementsInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        Perimetre portee = perimetre.courant();
        Page<EngagementEntity> page = engagementRepository.rechercher(input.exerciceId(), input.structureId(),
                input.typeDepense(), input.etat() == null ? EnumSet.allOf(EtatEngagement.class) : EnumSet.of(input.etat()),
                motifRecherche(input.texte()), portee.toutes(), portee.pourRequete(),
                CircuitReferentielBudgetaire.page(input.pageable(), Sort.by(Sort.Direction.DESC, "etabliLe", "numero")));
        Map<UUID, EngagementOutput> parId = dossiers.fiches(page.getContent()).stream()
                .collect(Collectors.toMap(EngagementOutput::id, Function.identity()));
        return CircuitReferentielBudgetaire.versPageRecord(page.map(b -> parId.get(b.getId())));
    }

    @Transactional(readOnly = true)
    public EngagementDetailOutput consulter(UUID engagementId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);
        return dossiers.detail(dossiers.accessible(engagementId));
    }

    /** Support, circuit et pièces d'une dépense envisagée, avant toute écriture (US-BUD-205). */
    @Transactional(readOnly = true)
    public RegleEngagementOutput regle(RegleEngagementInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        ReglesEngagement.Regle regle = regles.pour(input.typeDepense(), lignes.structure(input.structureId()),
                input.montant(), LocalDate.now(horloge));
        return new RegleEngagementOutput(regle.tranche(), regle.tranche() == null ? null : regle.tranche().libelle(),
                regle.support(), regle.support().libelle(), regle.circuit(), regle.circuit().etapes(),
                regle.pieces().stream().map(p -> new PieceExigeeOutput(p.type(), p.type().libelle(), p.nombre(), 0))
                        .toList());
    }

    /** Tranches de marchés à engager sur cette année, pas encore reprises (US-BUD-212). */
    @Transactional(readOnly = true)
    public List<RepriseOutput> reprises(int annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        Perimetre portee = perimetre.courant();
        List<RepriseEngagementEntity> attendues = repriseRepository.findByAnneeAndReprisParIdIsNull(annee);
        Map<UUID, EngagementEntity> marches = engagementRepository.findAllById(attendues.stream()
                        .map(RepriseEngagementEntity::getEngagementId).toList()).stream()
                .filter(b -> b.getEtat() != EtatEngagement.ANNULE && portee.couvre(b.getStructureId()))
                .collect(Collectors.toMap(EngagementEntity::getId, Function.identity()));
        Map<UUID, String> structures = lignes.structures(marches.values().stream()
                .map(EngagementEntity::getStructureId).collect(Collectors.toSet()));
        return attendues.stream().filter(r -> marches.containsKey(r.getEngagementId())).map(r -> {
            EngagementEntity marche = marches.get(r.getEngagementId());
            return DossierEngagement.reprise(r, marche, structures.get(marche.getStructureId()));
        }).toList();
    }

    @Transactional(readOnly = true)
    public FichierExport telechargerPiece(PieceEngagementInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);
        return pieces.lire(piece(dossiers.accessible(input.engagementId()), input.pieceId()).getDocumentId());
    }

    private PieceEngagementEntity piece(EngagementEntity be, UUID pieceId) {
        return pieceRepository.findById(pieceId).filter(p -> p.getEngagementId().equals(be.getId()))
                .orElseThrow(() -> new RessourceIntrouvableException("Cette pièce n'est pas jointe au bon "
                        + be.getNumero() + "."));
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
