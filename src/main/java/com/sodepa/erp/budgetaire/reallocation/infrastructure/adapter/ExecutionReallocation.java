package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.LigneReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.VersionRectifieeEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.VersionRectifieeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Déplace le crédit d'une réallocation et établit la version rectifiée du
 * budget (US-BUD-307, RG-BUD-033).
 */
@Component
@RequiredArgsConstructor
public class ExecutionReallocation {

    private final MoteurExecution moteur;
    private final DossierReallocation dossier;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final VersionRectifieeRepository versionRepository;
    private final SuiviReallocation suivi;
    private final Clock horloge;

    /**
     * Rejoint la transaction de l'appelant. Acceptée, la demande passe à
     * « exécutée », ou « à régulariser » pour une mesure conservatoire qui
     * relève du CA ; refusée, rien ne change.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public ResultatOperation executer(ReallocationEntity r) {
        // Verrou d'abord : les versions se suivent dans l'ordre des opérations du journal.
        exerciceRepository.verrouiller(r.getExerciceId());
        ResultatOperation resultat = moteur.executer(DemandeOperation.reallocation(r.cle(),
                new PieceOrigine("BUDGET", "REALLOCATION", r.getNumero()), r.getLigneSourceId(), r.getLigneCibleId(),
                r.getMontant()));
        if (!resultat.acceptee()) {
            return resultat;
        }
        Map<UUID, LigneReallocation> apres = dossier.lignes(List.of(r));
        LigneReallocation source = apres.get(r.getLigneSourceId());
        int rang = versionRepository.dernierRang(r.getExerciceId()) + 1;
        r.setSourceCreditOuvert(source.creditOuvert() + r.getMontant());
        r.setSourceConsomme(source.consomme());
        r.setCibleCreditOuvert(apres.get(r.getLigneCibleId()).creditOuvert() - r.getMontant());
        r.setOperationId(resultat.operationId());
        r.setExecuteePar(suivi.moi());
        r.setExecuteeLe(horloge.instant());
        r.setMotifRetour(null);
        r.setEtat(r.isMesureConservatoire() && r.getNiveau() == NiveauReallocation.NIVEAU_3
                ? EtatReallocation.A_REGULARISER_CA : EtatReallocation.EXECUTEE);
        versionRepository.save(VersionRectifieeEntity.builder()
                .id(UUID.randomUUID())
                .exerciceId(r.getExerciceId())
                .rang(rang)
                .reallocationId(r.getId())
                .operationId(resultat.operationId())
                .etablieLe(r.getExecuteeLe())
                .etabliePar(r.getExecuteePar())
                .build());
        return resultat;
    }
}
