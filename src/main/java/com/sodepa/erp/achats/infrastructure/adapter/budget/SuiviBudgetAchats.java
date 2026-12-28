package com.sodepa.erp.achats.infrastructure.adapter.budget;

import com.sodepa.erp.achats.infrastructure.entities.EtatVisaBesoin;
import com.sodepa.erp.achats.infrastructure.entities.ExpressionBesoinEntity;
import com.sodepa.erp.achats.infrastructure.entities.MarcheDossierEntity;
import com.sodepa.erp.achats.infrastructure.entities.MarcheReceptionPvEntity;
import com.sodepa.erp.achats.infrastructure.entities.ResultatConformitePv;
import com.sodepa.erp.achats.infrastructure.entities.StatutMarcheDossier;
import com.sodepa.erp.achats.infrastructure.entities.TypeProcedureAchat;
import com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheReceptionPvRepository;
import com.sodepa.erp.budgetaire.engagement.application.EngagementSigne;
import com.sodepa.erp.budgetaire.engagement.application.EngagementsDesModules;
import com.sodepa.erp.budgetaire.engagement.application.EngagementsDesModules.DepenseAttribuee;
import com.sodepa.erp.budgetaire.engagement.application.EngagementsDesModules.EngagementAnnule;
import com.sodepa.erp.budgetaire.ligne.application.ImputationSaisie;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.budgetaire.liquidation.application.FactureRecue;
import com.sodepa.erp.budgetaire.liquidation.application.LiquidationPrononcee;
import com.sodepa.erp.budgetaire.paiement.application.PaiementsDeLaTresorerie.PaiementConstate;
import com.sodepa.erp.budgetaire.visa.application.VisasDesModules;
import com.sodepa.erp.budgetaire.visa.application.VisasDesModules.PieceAViser;
import com.sodepa.erp.budgetaire.visa.application.VisasDesModules.VisaPrononce;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Fait suivre au budget la vie d'un achat, et reporte sur l'achat ce que le
 * budget en a fait (US-BUD-241 et 242).
 *
 * <p>
 * Le budget ne connaît pas les Achats : il reçoit leurs demandes par ses ports
 * et publie ses décisions, écoutées ici dans la même transaction.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SuiviBudgetAchats {

    /** Nom sous lequel le budget connaît les Achats. */
    public static final String MODULE = "ACHATS";

    /** États d'un dossier dont la commande est attribuée. */
    private static final Set<StatutMarcheDossier> ATTRIBUES = EnumSet.of(StatutMarcheDossier.ATTRIBUE,
            StatutMarcheDossier.ENGAGE_BUDGET, StatutMarcheDossier.SIGNE, StatutMarcheDossier.NOTIFIE,
            StatutMarcheDossier.LIVRAISON_EN_COURS, StatutMarcheDossier.RECEPTIONNE, StatutMarcheDossier.LIQUIDE,
            StatutMarcheDossier.SOLDE);

    private static final Set<EtatVisaBesoin> EN_COURS = EnumSet.of(EtatVisaBesoin.A_VISER, EtatVisaBesoin.VISE);

    private final ExpressionBesoinRepository besoins;
    private final MarcheDossierRepository dossiers;
    private final MarcheReceptionPvRepository receptions;
    private final LignesImputables lignes;
    private final VisasDesModules visas;
    private final EngagementsDesModules engagements;
    private final ApplicationEventPublisher evenements;

    // ─── Demande d'acquisition (US-BUD-241) ─────────────────────────────────

    /**
     * Demande le visa d'un besoin approuvé, sur sa ligne et son montant.
     *
     * <p>
     * Sans ligne ou sans montant, rien n'est demandé et la raison se lit sur la
     * demande : l'approbation du besoin ne se perd pas pour autant.
     * </p>
     */
    public void demanderVisa(ExpressionBesoinEntity besoin) {
        if (EN_COURS.contains(besoin.etatDuVisa()) && !besoin.isStockDisponible()) {
            return;
        }
        if (EN_COURS.contains(besoin.getVisaBudgetaire())) {
            visas.abandonnerPiece(MODULE, besoin.getId(), "La demande " + besoin.getNumero() + " a changé.");
        }
        besoin.setVisaId(null);
        besoin.setVisaNumero(null);
        besoin.setVisaLigneId(besoin.getLigneBudgetaireId());
        besoin.setVisaMontant(besoin.montantAViser());
        String empechement = empechement(besoin);
        besoin.setVisaMotif(empechement);
        besoin.setVisaBudgetaire(empechement == null ? EtatVisaBesoin.A_VISER : EtatVisaBesoin.NON_DEMANDE);
        if (empechement == null) {
            besoin.setVisaId(visas.demanderPour(new PieceAViser(MODULE, besoin.getId(), besoin.getNumero(),
                    besoin.getMotif(), besoin.getLigneBudgetaireId(), besoin.montantAViser(), compte(besoin))));
        }
        besoins.saveAndFlush(besoin);
    }

    private String empechement(ExpressionBesoinEntity besoin) {
        if (besoin.isStockDisponible()) {
            return "Article en stock : aucun achat à couvrir.";
        }
        if (besoin.getLigneBudgetaireId() == null) {
            return "Choisissez la ligne budgétaire de cette demande.";
        }
        if (besoin.montantAViser() <= 0) {
            return "Estimez le montant de cette demande.";
        }
        return lignes.imputable(besoin.getLigneBudgetaireId()).isEmpty() ? ImputationSaisie.MESSAGE_LIGNE_INTROUVABLE
                : null;
    }

    /** Celui qui exprime le besoin est prévenu de la décision, et ne vise pas sa propre demande. */
    private static String compte(ExpressionBesoinEntity besoin) {
        return besoin.getDemandeur() == null || besoin.getDemandeur().getUtilisateur() == null ? null
                : besoin.getDemandeur().getUtilisateur().getId().toString();
    }

    /** Une commande attribuée fige la ligne et le montant de sa demande. */
    public void exigerNonAttribue(ExpressionBesoinEntity besoin) {
        if (dossiers.existsByExpressionBesoinIdAndStatutInAndIdNot(besoin.getId(), ATTRIBUES, besoin.getId())) {
            throw new ConflitMetierException("BESOIN_DEJA_ATTRIBUE", "La demande " + besoin.getNumero()
                    + " a déjà une commande attribuée : elle ne change plus.");
        }
    }

    @EventListener
    @Transactional
    public void visaPrononce(VisaPrononce visa) {
        if (!MODULE.equals(visa.module())) {
            return;
        }
        besoins.findById(visa.pieceId()).filter(b -> visa.visaId().equals(b.getVisaId())).ifPresent(b -> {
            b.setVisaBudgetaire(visa.accorde() ? EtatVisaBesoin.VISE : EtatVisaBesoin.REFUSE);
            b.setVisaNumero(visa.numero());
            b.setVisaMotif(visa.accorde() ? null : visa.motif());
            besoins.saveAndFlush(b);
            log.info("Demande {} : visa {} {}.", b.getNumero(), visa.numero(), visa.accorde() ? "accordé" : "refusé");
        });
    }

    // ─── Attribution (US-BUD-242) ───────────────────────────────────────────

    /** Contrôle qu'une commande peut s'attribuer ; rejoué à la validation de la demande. */
    public void exigerAttribuable(MarcheDossierEntity dossier, UUID ligneId) {
        if (ATTRIBUES.contains(dossier.getStatut()) || dossier.getStatut() == StatutMarcheDossier.ANNULE) {
            throw new ConflitMetierException("DOSSIER_DEJA_ATTRIBUE", "Le dossier " + dossier.getNumeroDossier()
                    + " est déjà attribué, ou annulé.");
        }
        if (dossier.getFournisseur() == null) {
            throw new ConflitMetierException("FOURNISSEUR_A_CHOISIR",
                    "Choisissez le fournisseur du dossier " + dossier.getNumeroDossier() + " avant de l'attribuer.");
        }
        ExpressionBesoinEntity besoin = dossier.getExpressionBesoin();
        if (besoin == null) {
            exigerSansBesoin(dossier, ligneId);
        } else if (besoin.etatDuVisa() != EtatVisaBesoin.VISE) {
            throw new ConflitMetierException("BESOIN_NON_VISE", "La demande " + besoin.getNumero()
                    + " n'est pas visée par le service du budget : la commande ne s'attribue pas.");
        } else if (dossiers.existsByExpressionBesoinIdAndStatutInAndIdNot(besoin.getId(), ATTRIBUES, dossier.getId())) {
            throw new ConflitMetierException("BESOIN_DEJA_ATTRIBUE",
                    "Un autre dossier de la demande " + besoin.getNumero() + " est déjà attribué.");
        }
    }

    /** Lettre commande et marché s'engagent sur leur contrat ; en dessous, le visa est préalable (RG-BUD-023). */
    private static void exigerSansBesoin(MarcheDossierEntity dossier, UUID ligneId) {
        switch (dossier.getTypeProcedure()) {
            case LETTRE_COMMANDE, MARCHE_PUBLIC_CIPM -> {
                if (ligneId == null) {
                    throw new RequeteInvalideException("LIGNE_BUDGETAIRE_OBLIGATOIRE",
                            "Choisissez la ligne budgétaire du dossier " + dossier.getNumeroDossier() + ".");
                }
            }
            case ACHAT_DIRECT -> throw new ConflitMetierException("ACHAT_PAR_CAISSE_B", "Le dossier "
                    + dossier.getNumeroDossier() + " est un achat direct : la caisse B le paie, sans bon d'engagement.");
            default -> throw new ConflitMetierException("VISA_BUDGETAIRE_REQUIS", "Le dossier "
                    + dossier.getNumeroDossier() + " n'a pas d'expression de besoin visée par le service du budget.");
        }
    }

    /** Attribue la commande et propose son bon d'engagement au service du budget. */
    public void attribuer(MarcheDossierEntity dossier) {
        exigerAttribuable(dossier, dossier.getLigneBudgetaireId());
        ExpressionBesoinEntity besoin = dossier.getExpressionBesoin();
        dossier.setStatut(StatutMarcheDossier.ATTRIBUE);
        dossiers.saveAndFlush(dossier);
        engagements.proposer(new DepenseAttribuee(MODULE, dossier.getId(), dossier.getNumeroDossier(),
                dossier.getObjet(), besoin == null ? null : besoin.getVisaId(),
                besoin == null ? dossier.getLigneBudgetaireId() : besoin.getLigneBudgetaireId(),
                enFcfa(dossier.getMontantTtc()), dossier.getFournisseurNom(), dossier.getFournisseur().getId()));
    }

    /** Aucune commande ne part sans bon signé (RG-BUD-003) ; un achat direct se paie par la caisse B. */
    public void exigerEngage(MarcheDossierEntity dossier) {
        if (dossier.getEngagementId() == null && dossier.getTypeProcedure() != TypeProcedureAchat.ACHAT_DIRECT) {
            throw new ConflitMetierException("ENGAGEMENT_NON_SIGNE", "Le dossier " + dossier.getNumeroDossier()
                    + " n'a pas de bon d'engagement signé : le fournisseur ne se notifie pas encore.");
        }
    }

    @EventListener
    @Transactional
    public void engagementSigne(EngagementSigne bon) {
        // Le bon initial fait foi : un complément porte le même dossier.
        dossier(bon.dossierModule(), bon.dossierId()).filter(d -> d.getEngagementId() == null).ifPresent(d -> {
            d.setEngagementId(bon.engagementId());
            d.setEngagementNumero(bon.numero());
            d.setStatut(StatutMarcheDossier.ENGAGE_BUDGET);
            dossiers.saveAndFlush(d);
        });
    }

    @EventListener
    @Transactional
    public void engagementAnnule(EngagementAnnule bon) {
        dossier(bon.module(), bon.dossierId())
                .filter(d -> d.getEngagementId() == null || d.getEngagementId().equals(bon.engagementId()))
                .filter(d -> d.getStatut() != StatutMarcheDossier.ANNULE).ifPresent(d -> {
                    d.setEngagementId(null);
                    d.setEngagementNumero(null);
                    d.setStatut(StatutMarcheDossier.ATTRIBUE);
                    dossiers.saveAndFlush(d);
                });
    }

    // ─── Réception, liquidation, paiement (US-BUD-242 et 243) ───────────────

    /** Réception acceptée et facture enregistrée : la dépense est proposée à la liquidation de l'ordonnateur. */
    public void factureEnregistree(MarcheReceptionPvEntity pv) {
        if (pv.getResultatConformite() == ResultatConformitePv.NON_CONFORME_REJETE || pv.isLiquidationValidee()
                || pv.getNumeroFactureDefinitive() == null || pv.getNumeroFactureDefinitive().isBlank()
                || pv.getMontantFactureLiquide() == null || pv.getMontantFactureLiquide().signum() <= 0) {
            return;
        }
        MarcheDossierEntity dossier = pv.getDossier();
        evenements.publishEvent(new FactureRecue(MODULE, dossier.getId(), dossier.getNumeroDossier(),
                pv.getNumeroFactureDefinitive().strip(), null, enFcfa(pv.getMontantFactureLiquide())));
    }

    @EventListener
    @Transactional
    public void liquidationPrononcee(LiquidationPrononcee liquidation) {
        dossier(liquidation.dossierModule(), liquidation.dossierId()).ifPresent(d -> {
            receptions.findByDossierId(d.getId()).stream()
                    .filter(pv -> liquidation.referenceFacture() != null && pv.getNumeroFactureDefinitive() != null
                            && liquidation.referenceFacture().equalsIgnoreCase(pv.getNumeroFactureDefinitive().strip()))
                    .forEach(pv -> {
                        pv.setLiquidationValidee(true);
                        pv.setDateLiquidation(Instant.now());
                        receptions.save(pv);
                    });
            d.setStatut(StatutMarcheDossier.LIQUIDE);
            dossiers.saveAndFlush(d);
        });
    }

    @EventListener
    @Transactional
    public void paiementConstate(PaiementConstate paiement) {
        if (paiement.solde()) {
            dossier(paiement.module(), paiement.dossierId()).ifPresent(d -> {
                d.setStatut(StatutMarcheDossier.SOLDE);
                dossiers.saveAndFlush(d);
            });
        }
    }

    private Optional<MarcheDossierEntity> dossier(String module, UUID dossierId) {
        return MODULE.equals(module) && dossierId != null ? dossiers.findById(dossierId) : Optional.empty();
    }

    private static long enFcfa(BigDecimal montant) {
        return montant.setScale(0, RoundingMode.CEILING).longValueExact();
    }
}
