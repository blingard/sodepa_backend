package com.sodepa.erp.budgetaire.execution.infrastructure.adapter;

import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.CorrectionInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.DesengagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiberationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiquidationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PaiementInput;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Port du budget pour les autres modules (US-BUD-240) : chaque opération passe
 * par {@link MoteurExecution} dans sa propre transaction. Un refus ou une
 * erreur du budget n'annule donc jamais ce que l'appelant était en train
 * d'écrire (RG-BUD-039).
 */
@Service
@RequiredArgsConstructor
public class ExecutionBudgetaireAdapter implements ExecutionBudgetaire {

    private final MoteurExecution moteur;
    private final LigneBudgetaireRepository ligneRepository;
    private final SituationLigneRepository situationRepository;

    /**
     * Rejoint la transaction de l'appelant : la décision exécutoire passe
     * l'exercice à l'état exécutoire puis ouvre ses lignes, d'un seul tenant.
     */
    @Override
    @Transactional
    public ResultatOperation ouvrir(OperationInput operation) {
        return moteur.executer(DemandeOperation.ouverture(operation));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation mettreDeCote(OperationInput operation) {
        return moteur.executer(DemandeOperation.miseDeCote(operation));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation liberer(LiberationInput operation) {
        return moteur.executer(DemandeOperation.liberation(operation));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation engager(EngagementInput operation) {
        return moteur.executer(DemandeOperation.engagement(operation));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation desengager(DesengagementInput operation) {
        return moteur.executer(DemandeOperation.desengagement(operation));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation liquider(LiquidationInput operation) {
        return moteur.executer(DemandeOperation.liquidation(operation));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation constaterPaiement(PaiementInput operation) {
        return moteur.executer(DemandeOperation.paiement(operation));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation imputerRecette(OperationInput operation) {
        return moteur.executer(DemandeOperation.recette(operation));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ResultatOperation corriger(CorrectionInput operation) {
        return moteur.executer(DemandeOperation.correction(operation));
    }

    @Override
    @Transactional(readOnly = true)
    public SituationLigne situation(UUID ligneId) {
        LigneBudgetaireEntity ligne = ligneRepository.findById(ligneId).orElseThrow(
                () -> new RessourceIntrouvableException("Aucune ligne budgétaire ne porte cet identifiant."));
        return situationRepository.findById(ligneId)
                .map(s -> s.versSituation(ligne.getCreditInitial()))
                .orElseGet(() -> SituationLigne.sansMouvement(ligne.getCreditInitial()));
    }
}
