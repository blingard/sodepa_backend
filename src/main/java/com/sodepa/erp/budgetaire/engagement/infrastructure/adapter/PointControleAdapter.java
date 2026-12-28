package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.ProjectionDemande;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.engagement.application.inputs.AjouterPointControleInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.PointControleOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.PointControleEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.event.DemandePointControleEvent;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.PointControleRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Liste de contrôle a priori, par type de dépense (US-BUD-206, F-BUD-018).
 *
 * <p>
 * Un point s'ajoute, se retire et se rétablit sous maker-checker ; il ne se
 * reformule pas, faute de quoi un contrôle déjà coché changerait de sens. Les
 * bons déjà établis gardent la liste de leur établissement.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PointControleAdapter {

    private static final MakerCheckerEntityName TYPE = MakerCheckerEntityName.BUDGET_POINT_CONTROLE;

    private final PointControleRepository pointRepository;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional
    public SubmissionOutput initAjouter(AjouterPointControleInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_POINT_CONTROLE);

        if (input.typeDepense() == null) {
            throw new RequeteInvalideException("TYPE_OBLIGATOIRE", "Choisissez le type de dépense.");
        }
        String libelle = texte(input.libelle(), 255, "LIBELLE_OBLIGATOIRE", "Indiquez ce qu'il faut contrôler.");
        refuserDoublon(input.typeDepense(), libelle);
        UUID id = UUID.randomUUID();
        DemandePointControleEvent demande =
                new DemandePointControleEvent(OperationReferentiel.CREER, input.typeDepense(), libelle, null);
        return new SubmissionOutput(circuit.soumettre(TYPE, id, demande.versCharge(),
                demande.operation().typeMakerChecker()), id);
    }

    @Transactional
    public SubmissionOutput initRetirer(ChangerEtatInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_POINT_CONTROLE);
        String motif = texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif du retrait.");
        return changer(input.id(), OperationReferentiel.DESACTIVER, motif);
    }

    @Transactional
    public SubmissionOutput initRetablir(ChangerEtatInput input) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_BUDGET_POINT_CONTROLE);
        return changer(input.id(), OperationReferentiel.REACTIVER, input.motif());
    }

    private SubmissionOutput changer(UUID id, OperationReferentiel operation, String motif) {
        PointControleEntity point = trouver(id);
        exigerChangement(point, operation);
        circuit.refuserSiDemandeEnAttente(TYPE, id, "POINT_DEMANDE_EN_ATTENTE",
                "Une demande sur ce point de contrôle attend déjà sa validation.");
        DemandePointControleEvent demande =
                new DemandePointControleEvent(operation, point.getTypeDepense(), null, motif);
        return new SubmissionOutput(circuit.soumettreChangement(TYPE, id, demande.versCharge(),
                Map.of("libelle", point.getLibelle(), "actif", point.isActif()),
                demande.operation().typeMakerChecker()), id);
    }

    @Transactional
    public void decider(DeciderDemandeInput input) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE);

        CircuitReferentielBudgetaire.DecisionOuverte decision = circuit.ouvrirDecision(TYPE, input.requestId(),
                input.decision(), input.notes(), "Aucune demande sur la liste de contrôle ne porte cet identifiant.");
        if (decision.acceptee()) {
            appliquer(decision.demande(), decision.validateur());
        }
        circuit.cloturer(decision, input.notes());
    }

    private void appliquer(MakerCheckerRequestEntity demande, String validateur) {
        DemandePointControleEvent charge = DemandePointControleEvent.depuisCharge(demande.getPayload());
        UUID id = UUID.fromString(demande.getEntityPk());
        if (charge.operation() == OperationReferentiel.CREER) {
            refuserDoublon(charge.typeDepense(), charge.libelle());
            PointControleEntity point = nouveau(demande, charge, id);
            point.setOrdre(pointRepository.dernierOrdre(charge.typeDepense()) + 1);
            point.setValidePar(validateur);
            point.setValideLe(horloge.instant());
            pointRepository.saveAndFlush(point);
        } else {
            PointControleEntity point = trouver(id);
            exigerChangement(point, charge.operation());
            reporter(point, charge);
            point.setModifiePar(demande.getMakerId());
            point.setModifieLe(horloge.instant());
            pointRepository.saveAndFlush(point);
        }
        log.info("Liste de contrôle : {} appliquée (demande {}).", charge.operation(), demande.getId());
    }

    @Transactional(readOnly = true)
    public PageRecord<DemandeBudgetaireOutput<PointControleOutput>> demandesEnAttente(Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE);
        return circuit.demandesEnAttente(TYPE, pageable, demande -> {
            DemandePointControleEvent charge = DemandePointControleEvent.depuisCharge(demande.getPayload());
            UUID id = UUID.fromString(demande.getEntityPk());
            if (charge.operation() == OperationReferentiel.CREER) {
                return ProjectionDemande.creation(sortie(nouveau(demande, charge, id)));
            }
            PointControleEntity actuel = trouver(id);
            PointControleEntity projete = actuel.toBuilder().build();
            reporter(projete, charge);
            return new ProjectionDemande<>(charge.operation(), charge.motif(), sortie(projete), sortie(actuel));
        });
    }

    /** Toute la liste, retraits compris ; quelques dizaines de points, donc sans pagination. */
    @Transactional(readOnly = true)
    public List<PointControleOutput> lister() {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);
        return pointRepository.findAllByOrderByTypeDepenseAscOrdreAsc().stream().map(PointControleAdapter::sortie)
                .toList();
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    private void refuserDoublon(TypeDepense type, String libelle) {
        if (pointRepository.existsByTypeDepenseAndLibelleIgnoreCase(type, libelle)) {
            throw new ConflitMetierException("POINT_EXISTANT", "Ce point figure déjà dans la liste « " + type.libelle()
                    + " » : rétablissez-le s'il a été retiré.");
        }
    }

    private static void exigerChangement(PointControleEntity point, OperationReferentiel operation) {
        if (point.isActif() != (operation == OperationReferentiel.DESACTIVER)) {
            throw new ConflitMetierException("POINT_DEJA_DANS_CET_ETAT",
                    point.isActif() ? "Ce point est déjà dans la liste." : "Ce point est déjà retiré.");
        }
    }

    private static PointControleEntity nouveau(MakerCheckerRequestEntity demande, DemandePointControleEvent charge,
                                               UUID id) {
        return PointControleEntity.builder().id(id).typeDepense(charge.typeDepense()).libelle(charge.libelle())
                .ordre(0).actif(true).demandeCreationId(demande.getId()).creePar(demande.getMakerId())
                .creeLe(demande.getCreatedAt()).build();
    }

    private static void reporter(PointControleEntity point, DemandePointControleEvent charge) {
        boolean retrait = charge.operation() == OperationReferentiel.DESACTIVER;
        point.setActif(!retrait);
        point.setMotifDesactivation(retrait ? charge.motif() : null);
    }

    private PointControleEntity trouver(UUID id) {
        return pointRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Ce point de contrôle n'existe pas."));
    }

    private static PointControleOutput sortie(PointControleEntity p) {
        return new PointControleOutput(p.getId(), p.getTypeDepense(), p.getTypeDepense().libelle(), p.getLibelle(),
                p.getOrdre(), p.isActif(), p.getMotifDesactivation());
    }
}
