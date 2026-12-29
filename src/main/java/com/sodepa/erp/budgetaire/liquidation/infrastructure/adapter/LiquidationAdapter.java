package com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.DossierEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EtablissementEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PieceEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.PieceEngagementRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ComplementInput;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.LiquiderInput;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ListerLiquidationsInput;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.LiquidationEntity;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.TypeLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.repo.LiquidationRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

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
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.motifRecherche;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Liquidation des bons d'engagement par l'ordonnateur, et engagement
 * complémentaire quand une facture les dépasse (US-BUD-214, US-BUD-215).
 *
 * <p>
 * On ne liquide jamais plus que l'engagé. L'écart d'une facture attend un bon
 * complémentaire, qui suit le même circuit ; sa signature liquide le solde
 * ({@link SuitesDeSignature}).
 * </p>
 */
@Service
@RequiredArgsConstructor
public class LiquidationAdapter {

    private final LiquidationRepository liquidationRepository;
    private final EngagementRepository engagementRepository;
    private final PieceEngagementRepository pieceRepository;
    private final PrononceLiquidation prononce;
    private final EtablissementEngagement etablissement;
    private final DossierEngagement dossiers;
    private final LignesDepense lignes;
    private final MoteurExecution moteur;
    private final PerimetreBudgetaire perimetre;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final Clock horloge;

    // ─── Liquider ───────────────────────────────────────────────────────────

    @Transactional
    public LiquidationOutput liquider(LiquiderInput input) {
        utilsService.hasPermission(Permissions.LIQUIDER_BUDGET_ENGAGEMENT);

        EngagementEntity be = dossiers.aModifier(input.engagementId());
        exigerLiquidable(be);
        LiquidationEntity facture = input.propositionId() == null ? nouvelle(be, input) : proposee(be, input);
        exigerPieces(be, facture, input.pieces());

        long reste = be.resteALiquider();
        long aLiquider = Math.min(facture.getMontantFacture(), reste);
        List<ImputationLigne> imputations = imputations(be, input.imputations(), aLiquider);
        facture.setMontantEnAttente(facture.getMontantFacture() - aLiquider);
        facture.setDefinitive(input.definitive());
        prononce.prononcer(facture, be, imputations);
        joindre(be, facture, input.pieces());
        return sortie(facture);
    }

    private void exigerLiquidable(EngagementEntity be) {
        if (be.getTypeDepense() == TypeDepense.CAISSE_B) {
            throw new ConflitMetierException("CAISSE_B_A_JUSTIFIER",
                    "Un réapprovisionnement de la caisse B se solde par sa justification, pas par une facture.");
        }
        if (!be.getEtat().liquidable()) {
            throw new ConflitMetierException("ENGAGEMENT_NON_LIQUIDABLE", be.getSigneLe() == null
                    ? "Le bon " + be.getNumero() + " n'est pas signé : il ne se liquide pas."
                    : "Le bon " + be.getNumero() + " n'a plus rien à liquider.", Map.of("etat", be.getEtat()));
        }
        if (utilsService.getCurrentUserData().userId().equals(be.getEtabliPar())) {
            throw new ConflitMetierException("LIQUIDATION_PAR_SON_AUTEUR", "Vous avez établi le bon " + be.getNumero()
                    + " : une autre personne le liquide (règle des quatre yeux).");
        }
    }

    private LiquidationEntity nouvelle(EngagementEntity be, LiquiderInput input) {
        String reference = texte(input.referenceFacture(), 100, "REFERENCE_OBLIGATOIRE",
                "Indiquez la référence de la facture.");
        if (input.montantFacture() == null || input.montantFacture() <= 0) {
            throw new RequeteInvalideException("MONTANT_OBLIGATOIRE", "Indiquez le montant de la facture.");
        }
        if (input.dateFacture() != null && input.dateFacture().isAfter(LocalDate.now(horloge))) {
            throw new RequeteInvalideException("DATE_FUTURE", "La date de la facture est dans le futur : vérifiez-la.");
        }
        if (liquidationRepository.existsByEngagementIdAndReferenceFactureIgnoreCaseAndEtat(be.getId(), reference,
                EtatLiquidation.PRONONCEE)) {
            throw new ConflitMetierException("FACTURE_DEJA_LIQUIDEE",
                    "La facture " + reference + " est déjà liquidée sur le bon " + be.getNumero() + ".");
        }
        return LiquidationEntity.builder().id(UUID.randomUUID()).engagementId(be.getId())
                .type(TypeLiquidation.FACTURE).referenceFacture(reference).dateFacture(input.dateFacture())
                .montantFacture(input.montantFacture()).montant(0L).montantEnAttente(0L).build();
    }

    private LiquidationEntity proposee(EngagementEntity be, LiquiderInput input) {
        LiquidationEntity proposition = trouver(input.propositionId());
        if (!proposition.getEngagementId().equals(be.getId()) || proposition.getEtat() != EtatLiquidation.PROPOSEE) {
            throw new ConflitMetierException("PROPOSITION_DEJA_TRAITEE",
                    "Cette proposition de liquidation est déjà traitée, ou ne concerne pas ce bon.");
        }
        return proposition;
    }

    private void exigerPieces(EngagementEntity be, LiquidationEntity facture, Map<TypePiece, MultipartFile> deposees) {
        List<String> manquantes = manquantes(be, facture).stream()
                .filter(t -> deposees == null || deposees.get(t) == null || deposees.get(t).isEmpty())
                .map(TypePiece::libelle).toList();
        if (!manquantes.isEmpty()) {
            throw new ConflitMetierException("PIECES_DE_LIQUIDATION_MANQUANTES", "Pièce manquante pour liquider le bon "
                    + be.getNumero() + " : " + String.join(", ", manquantes) + ".", Map.of("pieces", manquantes));
        }
    }

    /** Pièces exigées que la proposition ne porte pas déjà. */
    private List<TypePiece> manquantes(EngagementEntity be, LiquidationEntity facture) {
        Set<TypePiece> jointes = pieceRepository.findByLiquidationIdIn(List.of(facture.getId())).stream()
                .map(PieceEngagementEntity::getType).collect(Collectors.toSet());
        return PiecesLiquidation.pour(be.getTypeDepense()).stream().filter(t -> !jointes.contains(t)).toList();
    }

    private void joindre(EngagementEntity be, LiquidationEntity facture, Map<TypePiece, MultipartFile> deposees) {
        if (deposees == null) {
            return;
        }
        deposees.forEach((type, fichier) -> {
            if (fichier != null && !fichier.isEmpty()) {
                PieceEngagementEntity piece = etablissement.joindre(be, type, fichier);
                piece.setLiquidationId(facture.getId());
                pieceRepository.saveAndFlush(piece);
            }
        });
    }

    private List<ImputationLigne> imputations(EngagementEntity be, List<ImputationLigne> demandees, long aLiquider) {
        if (demandees == null || demandees.isEmpty()) {
            return ImputationLigne.repartir(aLiquider, be.getImputations(), moteur.resteALiquider(be.cle()));
        }
        if (ImputationLigne.total(demandees) != aLiquider) {
            throw new RequeteInvalideException("REPARTITION_INEXACTE", "La répartition fait "
                    + fcfa(ImputationLigne.total(demandees)) + " ; il faut liquider " + fcfa(aLiquider) + ".");
        }
        return demandees;
    }

    // ─── Engagement complémentaire ──────────────────────────────────────────

    /** Établit le bon de l'écart, au même circuit que le bon initial ; 409 si le crédit ne le couvre pas. */
    @Transactional
    public EngagementDetailOutput completer(ComplementInput input) {
        utilsService.hasPermission(Permissions.ETABLIR_BUDGET_ENGAGEMENT);

        LiquidationEntity facture = trouver(input.liquidationId());
        EngagementEntity initial = dossiers.aModifier(facture.getEngagementId());
        if (facture.getMontantEnAttente() == 0) {
            throw new ConflitMetierException("SANS_ECART", "Cette facture n'a pas d'écart à couvrir.");
        }
        complementEnCours(facture).ifPresent(c -> {
            throw new ConflitMetierException("COMPLEMENT_EXISTANT",
                    "Le bon " + c.getNumero() + " couvre déjà l'écart de cette facture.");
        });
        List<ImputationLigne> imputations = input.imputations();
        if (imputations == null || imputations.isEmpty()) {
            if (initial.getImputations().size() > 1) {
                throw new RequeteInvalideException("IMPUTATION_OBLIGATOIRE",
                        "Le bon porte sur plusieurs lignes : indiquez celles qui prennent l'écart.");
            }
            imputations = List.of(new ImputationLigne(initial.getImputations().getFirst().ligneId(),
                    facture.getMontantEnAttente()));
        }
        if (ImputationLigne.total(imputations) != facture.getMontantEnAttente()) {
            throw new RequeteInvalideException("REPARTITION_INEXACTE",
                    "Le complément couvre exactement l'écart de " + fcfa(facture.getMontantEnAttente()) + ".");
        }
        EngagementEntity complement = etablissement.etablir(EtablissementEngagement.Nouveau.builder()
                .type(initial.getTypeDepense()).reference(facture.getReferenceFacture())
                .objet(tronquer("Complément du bon " + initial.getNumero() + " : " + initial.getObjet()))
                .beneficiaire(initial.getBeneficiaire()).fournisseurId(initial.getFournisseurId())
                .imputations(imputations).initial(initial).dossierModule(initial.getDossierModule())
                .dossierId(initial.getDossierId()).build());
        pieceRepository.findByLiquidationIdIn(List.of(facture.getId())).stream()
                .filter(p -> p.getType() == TypePiece.FACTURE).findFirst()
                .ifPresent(p -> etablissement.joindre(complement, TypePiece.FACTURE, p.getDocumentId(), p.getNom()));
        facture.setComplementId(complement.getId());
        liquidationRepository.saveAndFlush(facture);
        return dossiers.detail(complement);
    }

    private static String tronquer(String objet) {
        return objet.length() <= 500 ? objet : objet.substring(0, 499) + "…";
    }

    /** Complément établi et pas annulé : un complément annulé peut être remplacé. */
    private Optional<EngagementEntity> complementEnCours(LiquidationEntity facture) {
        return Optional.ofNullable(facture.getComplementId()).flatMap(engagementRepository::findById)
                .filter(c -> c.getEtat() != EtatEngagement.ANNULE);
    }

    // ─── Consultation ───────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public PageRecord<LiquidationOutput> lister(ListerLiquidationsInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        Perimetre portee = perimetre.courant();
        Page<LiquidationEntity> page = liquidationRepository.rechercher(
                input.etat() == null ? EnumSet.allOf(EtatLiquidation.class) : EnumSet.of(input.etat()),
                input.engagementId(), input.aPayer(), input.enAttente(), motifRecherche(input.texte()),
                portee.toutes(), portee.pourRequete(), CircuitReferentielBudgetaire.page(input.pageable(),
                        Sort.by(Sort.Order.desc("prononceLe").nullsFirst(), Sort.Order.desc("numero"))));
        Map<UUID, LiquidationOutput> parId = sorties(page.getContent()).stream()
                .collect(Collectors.toMap(LiquidationOutput::id, Function.identity()));
        return CircuitReferentielBudgetaire.versPageRecord(page.map(l -> parId.get(l.getId())));
    }

    private LiquidationEntity trouver(UUID id) {
        return liquidationRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Cette liquidation n'existe pas."));
    }

    public LiquidationOutput sortie(LiquidationEntity liquidation) {
        return sorties(List.of(liquidation)).getFirst();
    }

    private List<LiquidationOutput> sorties(List<LiquidationEntity> liquidations) {
        Set<UUID> bonIds = liquidations.stream()
                .flatMap(l -> Stream.of(l.getEngagementId(), l.getComplementId())).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, EngagementEntity> bons = engagementRepository.findAllById(bonIds).stream()
                .collect(Collectors.toMap(EngagementEntity::getId, Function.identity()));
        Map<UUID, String> structures = lignes.structures(bons.values().stream()
                .map(EngagementEntity::getStructureId).collect(Collectors.toSet()));
        Map<UUID, List<PieceEngagementEntity>> pieces = pieceRepository.findByLiquidationIdIn(liquidations.stream()
                        .map(LiquidationEntity::getId).toList()).stream()
                .collect(Collectors.groupingBy(PieceEngagementEntity::getLiquidationId));
        LignesDepense.Descriptions descriptions = lignes.decrire(liquidations.stream()
                .flatMap(l -> l.getImputations().stream()).map(ImputationLigne::ligneId).collect(Collectors.toSet()));
        NomsActeurs noms = circuit.noms(Stream.concat(
                liquidations.stream().flatMap(l -> Stream.of(Optional.ofNullable(l.getProposePar()),
                        Optional.ofNullable(l.getPrononcePar())).flatMap(Optional::stream)),
                pieces.values().stream().flatMap(List::stream).map(PieceEngagementEntity::getDeposePar)));
        return liquidations.stream().map(l -> {
            EngagementEntity be = bons.get(l.getEngagementId());
            EngagementEntity complement = Optional.ofNullable(l.getComplementId()).map(bons::get)
                    .filter(c -> c.getEtat() != EtatEngagement.ANNULE).orElse(null);
            return new LiquidationOutput(l.getId(), l.getNumero(), be.getId(), be.getNumero(),
                    structures.get(be.getStructureId()), be.getObjet(), be.getBeneficiaire(), l.getType(),
                    l.getType().libelle(), l.getEtat(), l.getReferenceFacture(), l.getDateFacture(),
                    l.getMontantFacture(), l.getMontant(), l.getMontantEnAttente(), motifAttente(l, be, complement),
                    l.getMontantEnAttente() > 0 && complement == null, complement == null ? null : complement.getId(),
                    complement == null ? null : complement.getNumero(), l.isDefinitive(), be.resteAPayer(),
                    noms.de(l.getProposePar()), l.getProposeLe(), noms.de(l.getPrononcePar()), l.getPrononceLe(),
                    l.getEcriturePiece(), l.getRapprocheeLe(),
                    l.getEtat() == EtatLiquidation.PROPOSEE
                            ? manquantes(be, l).stream().map(TypePiece::libelle).toList() : List.of(),
                    descriptions.de(l.getImputations()), pieces.getOrDefault(l.getId(), List.of()).stream().map(p -> new PieceOutput(p.getId(),
                            p.getType().name(), p.getType().libelle(), p.getNom(), noms.de(p.getDeposePar()),
                            p.getDeposeLe())).toList());
        }).toList();
    }

    /** Se lit au moment de l'affichage : un crédit réalloué depuis lève l'attente sans rien réécrire. */
    private String motifAttente(LiquidationEntity l, EngagementEntity be, EngagementEntity complement) {
        if (l.getMontantEnAttente() == 0) {
            return null;
        }
        if (complement != null) {
            return "complément " + complement.getNumero() + " à signer";
        }
        long disponible = lignes.decrire(be.getImputations().stream().map(ImputationLigne::ligneId).toList())
                .de(be.getImputations()).stream().mapToLong(i -> Math.max(0, i.disponible())).sum();
        return disponible < l.getMontantEnAttente() ? "crédit insuffisant pour l'écart" : "engagement complémentaire à établir";
    }
}
