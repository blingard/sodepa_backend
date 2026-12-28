package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.execution.application.outputs.RefusOperation;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.GesteReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Exécution d'une réallocation décidée, par le Service du Budget (US-BUD-307). */
@Service
@RequiredArgsConstructor
@Slf4j
public class ExecutionReallocationAdapter {

    private final DossierReallocation dossier;
    private final SuiviReallocation suivi;
    private final ExecutionReallocation execution;
    private final UtilsService utilsService;

    /** Refus du budget à l'exécution : le retour de la demande au Service du Budget est enregistré malgré le 409. */
    static final class ExecutionRefusee extends ConflitMetierException {
        private ExecutionRefusee(RefusOperation refus) {
            super(refus.code(), refus.message(), refus.details());
        }
    }

    /**
     * Le crédit n'était pas réservé depuis la décision : si la ligne source a
     * été engagée entre-temps, le budget refuse, et la demande revient au
     * Service du Budget, qui réessaie ou la classe.
     */
    @Transactional(noRollbackFor = ExecutionRefusee.class)
    public ReallocationDetailOutput executer(UUID reallocationId) {
        utilsService.hasPermission(Permissions.EXECUTER_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(reallocationId, GesteReallocation.EXECUTER);
        ResultatOperation resultat = execution.executer(r);
        if (!resultat.acceptee()) {
            r.setMotifRetour(resultat.refus().message());
            suivi.tracer(r, ActionReallocation.EXECUTION_REFUSEE, r.getMotifRetour());
            suivi.passerA(r, EtatReallocation.A_REVOIR);
            dossier.enregistrer(r);
            throw new ExecutionRefusee(resultat.refus());
        }
        suivi.tracer(r, ActionReallocation.EXECUTION, null);
        suivi.passerA(r, r.getEtat());
        log.info("Réallocation {} exécutée : {} FCFA.", r.getNumero(), r.getMontant());
        return dossier.enregistrer(r);
    }
}
