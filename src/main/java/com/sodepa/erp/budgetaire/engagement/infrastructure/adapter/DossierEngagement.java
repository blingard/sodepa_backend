package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.outputs.BonCommandeOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.ControleOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.PieceExigeeOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.RepriseOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.SignatureOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.BonCommandeEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.ControleEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PieceEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.RepriseEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.SignatureEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.BonCommandeRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.ControleEngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.PieceEngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.RepriseEngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.SignatureEngagementRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Lecture d'un bon d'engagement : accès, avancement de son dossier, fiches. */
@Component
@RequiredArgsConstructor
public class DossierEngagement {

    private final EngagementRepository engagementRepository;
    private final PieceEngagementRepository pieceRepository;
    private final ControleEngagementRepository controleRepository;
    private final SignatureEngagementRepository signatureRepository;
    private final RepriseEngagementRepository repriseRepository;
    private final BonCommandeRepository bonCommandeRepository;
    private final LignesDepense lignes;
    private final PerimetreBudgetaire perimetre;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final Clock horloge;

    // ─── Accès ──────────────────────────────────────────────────────────────

    public EngagementEntity accessible(UUID engagementId) {
        return dansLePerimetre(engagementRepository.findById(engagementId));
    }

    /** Le bon, verrouillé jusqu'à la fin de la transaction : à prendre avant toute écriture. */
    public EngagementEntity aModifier(UUID engagementId) {
        return dansLePerimetre(engagementRepository.verrouiller(engagementId));
    }

    private EngagementEntity dansLePerimetre(Optional<EngagementEntity> trouve) {
        EngagementEntity be = trouve
                .orElseThrow(() -> new RessourceIntrouvableException("Ce bon d'engagement n'existe pas."));
        perimetre.exigerAcces(be.getStructureId(), "Le bon " + be.getNumero());
        return be;
    }

    static ConflitMetierException refusEtat(EngagementEntity be, String sinon) {
        return new ConflitMetierException("ETAT_ENGAGEMENT", "Le bon " + be.getNumero() + " (" + be.getEtat().libelle()
                .toLowerCase(Locale.ROOT) + ") " + sinon + ".", Map.of("etat", be.getEtat()));
    }

    // ─── Avancement ─────────────────────────────────────────────────────────

    /** Pièces exigées et nombre joint ; la demande visée est attestée par son visa. */
    List<PieceExigeeOutput> piecesExigees(EngagementEntity be, List<PieceEngagementEntity> jointes) {
        return ReglesEngagement.piecesDe(be).stream().map(p -> {
            int nombre = (int) jointes.stream().filter(j -> j.getType() == p.type()).count();
            boolean attestee = p.type() == TypePiece.DEMANDE_ACQUISITION && be.getVisaId() != null;
            return new PieceExigeeOutput(p.type(), p.type().libelle(), p.nombre(), attestee ? Math.max(1, nombre) : nombre);
        }).toList();
    }

    /** Ce qui manque avant la signature, dit à l'utilisateur ; vide si le dossier est prêt. */
    public List<String> obstacles(EngagementEntity be) {
        return obstacles(piecesExigees(be, pieceRepository.findByEngagementIdOrderByDeposeLe(be.getId())),
                controleRepository.findByEngagementIdOrderByRang(be.getId()));
    }

    private static List<String> obstacles(List<PieceExigeeOutput> exigees, List<ControleEngagementEntity> controles) {
        List<String> obstacles = new ArrayList<>();
        exigees.stream().filter(PieceExigeeOutput::manque).forEach(p -> obstacles.add("Pièce manquante : " + p.libelle()
                + (p.nombre() > 1 ? " (" + p.jointes() + " sur " + p.nombre() + ")" : "")));
        controles.stream().filter(c -> c.getControlePar() == null)
                .forEach(c -> obstacles.add("Point à contrôler : " + c.getLibelle()));
        return obstacles;
    }

    /** L'utilisateur connecté peut-il décider de l'étape attendue ? */
    boolean aDecider(EngagementEntity be, List<SignatureEngagementEntity> signatures) {
        String moi = moi();
        return be.getEtat() == EtatEngagement.EN_SIGNATURE && !moi.equals(be.getEtabliPar())
                && utilsService.detientUnePermission(be.getEtape().permission())
                && signatures.stream().noneMatch(s -> s.getCycle().equals(be.getCycle()) && s.getActeur().equals(moi));
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }

    // ─── Fiches ─────────────────────────────────────────────────────────────

    public EngagementOutput fiche(EngagementEntity be) {
        return fiches(List.of(be)).getFirst();
    }

    public List<EngagementOutput> fiches(List<EngagementEntity> bons) {
        Map<UUID, String> structures = lignes.structures(bons.stream().map(EngagementEntity::getStructureId)
                .collect(Collectors.toSet()));
        Map<UUID, Integer> annees = lignes.annees(bons.stream().map(EngagementEntity::getExerciceId)
                .collect(Collectors.toSet()));
        NomsActeurs noms = circuit.noms(bons.stream().map(EngagementEntity::getEtabliPar));
        return bons.stream().map(b -> new EngagementOutput(b.getId(), b.getNumero(), b.getExerciceId(),
                annees.getOrDefault(b.getExerciceId(), 0), b.getStructureId(), structures.get(b.getStructureId()),
                b.getTypeDepense(), b.getTypeDepense().libelle(), b.getSupport(), b.getSupport().libelle(),
                b.getReferencePiece(), b.getObjet(), b.getBeneficiaire(), b.getMontant(),
                b.getMontant() - b.getMontantDesengage(), b.getMontantLiquide(), b.getMontantPaye(),
                b.resteALiquider(), b.resteAPayer(), b.getEtat(), b.getEtat().libelle(), b.getEtape(),
                b.getEtape() == null ? null : b.getEtape().libelle(), b.getEtabliPar(), noms.de(b.getEtabliPar()),
                b.getEtabliLe(), b.getSigneLe(), b.getEngagementInitialId(), b.getDossierModule(), b.getDossierId(),
                b.getPeriode())).toList();
    }

    public EngagementDetailOutput detail(EngagementEntity be) {
        List<PieceEngagementEntity> jointes = pieceRepository.findByEngagementIdOrderByDeposeLe(be.getId());
        List<ControleEngagementEntity> controles = controleRepository.findByEngagementIdOrderByRang(be.getId());
        // Les étapes d'un cycle se suivent dans l'ordre de leur déclaration.
        List<SignatureEngagementEntity> signatures = signatureRepository.findByEngagementId(be.getId()).stream()
                .sorted(Comparator.comparing(SignatureEngagementEntity::getCycle)
                        .thenComparing(SignatureEngagementEntity::getEtape)).toList();
        NomsActeurs noms = circuit.noms(Stream.of(Stream.of(be.getSignePar(), be.getAnnulePar()),
                jointes.stream().map(PieceEngagementEntity::getDeposePar),
                controles.stream().map(ControleEngagementEntity::getControlePar),
                signatures.stream().map(SignatureEngagementEntity::getActeur)).flatMap(Function.identity()));
        List<PieceExigeeOutput> exigees = piecesExigees(be, jointes);
        EngagementOutput fiche = fiche(be);
        return new EngagementDetailOutput(fiche, be.getTranche(),
                be.getTranche() == null ? null : be.getTranche().libelle(), be.getCircuit(), be.getCircuit().etapes(),
                be.getMontantContrat(), be.getVisaId(),
                lignes.decrire(be.getImputations().stream().map(ImputationLigne::ligneId).toList())
                        .de(be.getImputations()),
                exigees,
                jointes.stream().map(p -> new PieceOutput(p.getId(), p.getType().name(), p.getType().libelle(),
                        p.getNom(), noms.de(p.getDeposePar()), p.getDeposeLe())).toList(),
                controles.stream().map(c -> new ControleOutput(c.getId(), c.getLibelle(), noms.de(c.getControlePar()),
                        c.getControleLe())).toList(),
                signatures.stream().map(s -> new SignatureOutput(s.getCycle(), s.getEtape(), s.getEtape().libelle(),
                        s.getDecision(), noms.de(s.getActeur()), s.getLe(), s.getMotif())).toList(),
                repriseRepository.findByEngagementIdOrderByAnnee(be.getId()).stream()
                        .map(r -> reprise(r, be, fiche.structure())).toList(),
                bonCommandeRepository.findByEngagementId(be.getId())
                        .map(b -> commandes(List.of(b)).getFirst()).orElse(null),
                fiches(engagementRepository.findByEngagementInitialId(be.getId())),
                be.getMotifRefus(), noms.de(be.getSignePar()), noms.de(be.getAnnulePar()), be.getAnnuleLe(),
                be.getMotifAnnulation(), be.getTransmisFinancesLe(),
                be.getEtat() == EtatEngagement.ETABLI ? obstacles(exigees, controles) : List.of(),
                aDecider(be, signatures));
    }

    static RepriseOutput reprise(RepriseEngagementEntity r, EngagementEntity be, String structure) {
        return new RepriseOutput(r.getId(), r.getAnnee(), r.getMontant(), be.getId(), be.getNumero(), be.getObjet(),
                be.getBeneficiaire(), structure, r.getReprisParId());
    }

    List<BonCommandeOutput> commandes(List<BonCommandeEntity> commandes) {
        Map<UUID, EngagementEntity> bons = engagementRepository.findAllById(commandes.stream()
                        .map(BonCommandeEntity::getEngagementId).toList()).stream()
                .collect(Collectors.toMap(EngagementEntity::getId, Function.identity()));
        Map<UUID, String> structures = lignes.structures(bons.values().stream().map(EngagementEntity::getStructureId)
                .collect(Collectors.toSet()));
        NomsActeurs noms = circuit.noms(commandes.stream().map(BonCommandeEntity::getAnnulePar));
        LocalDate aujourdhui = LocalDate.now(horloge);
        return commandes.stream().map(c -> {
            EngagementEntity be = bons.get(c.getEngagementId());
            return new BonCommandeOutput(c.getId(), c.getNumero(), be.getId(), be.getNumero(),
                    structures.get(be.getStructureId()), be.getBeneficiaire(), be.getObjet(), be.getMontant(),
                    c.getEtat(), c.getSigneLe(), c.getEcheance(), c.getMiseEnDemeureLe(), c.getEcheanceDemeure(),
                    c.getAnnuleLe(), noms.de(c.getAnnulePar()), c.getMotif(), c.enRetard(aujourdhui),
                    c.annulable(aujourdhui));
        }).toList();
    }
}
