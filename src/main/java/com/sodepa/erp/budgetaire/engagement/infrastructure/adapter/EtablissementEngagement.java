package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense.Prefixe;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.PiecesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.inputs.RepriseInput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.ControleEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PieceEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PointControleEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.RepriseEngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.SupportCommande;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.ControleEngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.PieceEngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.PointControleRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.RepriseEngagementRepository;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.share.UtilsService;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Écrit un bon d'engagement et engage ses lignes, dans la transaction de
 * l'appelant : les deux ou rien (US-BUD-203, US-BUD-204).
 *
 * <p>
 * Le crédit s'engage dès l'établissement, pas à la signature : pendant le
 * circuit, personne d'autre ne doit pouvoir le prendre. Un refus le laisse
 * engagé, une annulation le rend (US-BUD-209, US-BUD-213).
 * </p>
 *
 * <p>
 * Aucune habilitation n'est contrôlée ici : l'établissement ordinaire, la paie,
 * la caisse B et le complément d'une facture ont chacun la leur.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EtablissementEngagement {

    static final String TYPE_GED = "BUDGET_ENGAGEMENT";

    private final EngagementRepository engagementRepository;
    private final PieceEngagementRepository pieceRepository;
    private final ControleEngagementRepository controleRepository;
    private final PointControleRepository pointRepository;
    private final RepriseEngagementRepository repriseRepository;
    private final ReglesEngagement regles;
    private final LignesDepense lignes;
    private final NumerosDepense numeros;
    private final PiecesDepense pieces;
    private final MoteurExecution moteur;
    private final UtilsService utilsService;
    private final Clock horloge;

    /**
     * Bon à écrire.
     *
     * @param cleVisa  clé de la mise de côté consommée ; nulle s'il n'y en a pas, ou plus
     * @param initial  bon que celui-ci complète, dont il reprend le circuit
     */
    @Builder
    public record Nouveau(TypeDepense type, String reference, String objet, String beneficiaire, UUID fournisseurId,
                          List<ImputationLigne> imputations, UUID visaId, String cleVisa, Long montantContrat,
                          List<RepriseInput> reprises, EngagementEntity initial, String dossierModule, UUID dossierId,
                          String periode) {
    }

    /** @throws ConflitMetierException {@code CREDIT_INSUFFISANT} et les autres refus du moteur ; rien n'est alors écrit */
    @Transactional(propagation = Propagation.MANDATORY)
    public EngagementEntity etablir(Nouveau n) {
        LignesDepense.Dossier dossier = lignes.controler(n.imputations());
        long montant = ImputationLigne.total(n.imputations());
        ReglesEngagement.Regle regle = regles.pour(n.type(), dossier.structure(),
                n.montantContrat() == null ? montant : n.montantContrat(), LocalDate.now(horloge));
        boolean complement = n.initial() != null;
        EngagementEntity be = EngagementEntity.builder()
                .id(UUID.randomUUID())
                .numero(numeros.suivant(Prefixe.BE, dossier.exercice(), dossier.structure().getId()))
                .exerciceId(dossier.exercice().getId())
                .structureId(dossier.structure().getId())
                .typeDepense(n.type())
                .tranche(regle.tranche())
                .support(complement ? SupportCommande.BON_ENGAGEMENT : regle.support())
                .circuit(complement ? n.initial().getCircuit() : regle.circuit())
                .objet(texte(n.objet(), 500, "OBJET_OBLIGATOIRE", "Indiquez l'objet de la dépense."))
                .beneficiaire(texte(n.beneficiaire(), 255, "BENEFICIAIRE_OBLIGATOIRE", "Indiquez le bénéficiaire."))
                .fournisseurId(n.fournisseurId())
                .referencePiece(texte(n.reference(), 100, "REFERENCE_OBLIGATOIRE", "Indiquez la référence de la pièce."))
                .montant(montant).montantLiquide(0L).montantPaye(0L).montantDesengage(0L)
                .montantContrat(n.montantContrat())
                .visaId(n.visaId())
                .engagementInitialId(complement ? n.initial().getId() : null)
                .dossierModule(n.dossierModule())
                .dossierId(n.dossierId())
                .periode(n.periode())
                .imputations(new ArrayList<>(n.imputations()))
                .etat(EtatEngagement.ETABLI)
                .cycle(0)
                .etabliPar(moi())
                .etabliLe(horloge.instant())
                .build();
        engagementRepository.saveAndFlush(be);
        moteur.executer(DemandeOperation.engagement(new EngagementInput(be.cle(), piece(be), null, n.cleVisa(),
                ImputationLigne.pourLeJournal(be.getImputations()), n.type() == TypeDepense.PAIE))).exigerAcceptee();
        figerLeControle(be);
        if (n.reprises() != null) {
            n.reprises().forEach(r -> repriseRepository.save(RepriseEngagementEntity.builder().id(UUID.randomUUID())
                    .engagementId(be.getId()).annee(r.annee()).montant(r.montant()).build()));
        }
        log.info("Bon {} établi : {} FCFA ({}).", be.getNumero(), montant, n.type());
        return be;
    }

    /**
     * Reprend sur un autre exercice ce qu'un bon signé n'a pas liquidé
     * (US-BUD-408) : même dépense, même circuit, signée par qui décide du
     * report. Sa pièce de référence est le bon d'origine, dont il garde le dossier.
     *
     * @param auteur qui a proposé le report
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public EngagementEntity reporter(EngagementEntity origine, List<ImputationLigne> imputations, String auteur) {
        LignesDepense.Dossier dossier = lignes.controlerSansPerimetre(imputations);
        EngagementEntity be = engagementRepository.saveAndFlush(EngagementEntity.builder()
                .id(UUID.randomUUID())
                .numero(numeros.suivant(Prefixe.BE, dossier.exercice(), dossier.structure().getId()))
                .exerciceId(dossier.exercice().getId())
                .structureId(dossier.structure().getId())
                .typeDepense(origine.getTypeDepense())
                .tranche(origine.getTranche())
                .support(origine.getSupport())
                .circuit(origine.getCircuit())
                .objet(origine.getObjet())
                .beneficiaire(origine.getBeneficiaire())
                .fournisseurId(origine.getFournisseurId())
                .referencePiece(origine.getNumero())
                .montant(ImputationLigne.total(imputations)).montantLiquide(0L).montantPaye(0L).montantDesengage(0L)
                .montantContrat(origine.getMontantContrat())
                .dossierModule(origine.getDossierModule())
                .dossierId(origine.getDossierId())
                .imputations(new ArrayList<>(imputations))
                .etat(EtatEngagement.SIGNE)
                .cycle(0)
                .etabliPar(auteur)
                .etabliLe(horloge.instant())
                .signePar(moi())
                .signeLe(horloge.instant())
                .transmisFinancesLe(horloge.instant())
                .build());
        moteur.executer(DemandeOperation.engagement(new EngagementInput(be.cle(), piece(be), null, null,
                ImputationLigne.pourLeJournal(be.getImputations()), false))).exigerAcceptee();
        pieceRepository.findByEngagementIdOrderByDeposeLe(origine.getId()).stream()
                .filter(p -> p.getLiquidationId() == null)
                .forEach(p -> joindre(be, p.getType(), p.getDocumentId(), p.getNom()));
        return be;
    }

    /** Copie la liste de contrôle du moment : la changer ensuite ne touche pas les bons établis (US-BUD-206). */
    private void figerLeControle(EngagementEntity be) {
        int rang = 0;
        for (PointControleEntity point : pointRepository.findByTypeDepenseAndActifTrueOrderByOrdre(be.getTypeDepense())) {
            controleRepository.save(ControleEngagementEntity.builder().id(UUID.randomUUID()).engagementId(be.getId())
                    .pointId(point.getId()).rang(rang++).libelle(point.getLibelle()).build());
        }
    }

    /** Archive une pièce dans la GED et la joint au bon. */
    public PieceEngagementEntity joindre(EngagementEntity be, TypePiece type, MultipartFile fichier) {
        DocumentGedEntity document = pieces.archiver(fichier, TYPE_GED, be.getId(), type.name(),
                type.libelle() + " du bon d'engagement " + be.getNumero());
        return joindre(be, type, document.getId(), document.getNomFichier());
    }

    /** Joint un document déjà archivé : la pièce du visa, le contrat d'un marché repris. */
    public PieceEngagementEntity joindre(EngagementEntity be, TypePiece type, UUID documentId, String nom) {
        return pieceRepository.saveAndFlush(PieceEngagementEntity.builder().id(UUID.randomUUID())
                .engagementId(be.getId()).type(type).documentId(documentId).nom(nom).deposePar(moi())
                .deposeLe(horloge.instant()).build());
    }

    public static PieceOrigine piece(EngagementEntity be) {
        return new PieceOrigine("BUDGET", "BON_ENGAGEMENT", be.getNumero());
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
