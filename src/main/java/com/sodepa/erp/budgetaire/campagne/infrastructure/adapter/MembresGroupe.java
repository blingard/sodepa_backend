package com.sodepa.erp.budgetaire.campagne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.RoleMembre;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.GroupeTravailRepository;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Ce que l'appartenance au groupe de travail permet, en plus des habilitations (US-BUD-503). */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MembresGroupe {

    private final GroupeTravailRepository groupeRepository;
    private final PerimetreBudgetaire perimetre;
    private final UtilsService utilsService;

    /** Rôle de l'utilisateur dans le groupe en vigueur. */
    public Optional<RoleMembre> monRole(UUID exerciceId) {
        UUID moi = utilsService.getCurrentUserIdOrNull();
        return moi == null ? Optional.empty() : groupeRepository.role(exerciceId, moi);
    }

    /** Le projet de budget couvre toutes les structures : il se lit avec cette vue, ou au titre du groupe. */
    public boolean voitToutLeProjet(UUID exerciceId) {
        return perimetre.courant().toutes() || monRole(exerciceId).isPresent();
    }

    public void exigerVueDuProjet(UUID exerciceId) {
        if (!voitToutLeProjet(exerciceId)) {
            throw new AccesRefuseException(
                    "Le projet de budget se lit au Service du Budget, à la DPD et dans le groupe de travail.");
        }
    }

    /** Le président et le secrétaire enregistrent les validations du groupe. */
    public boolean estAuBureau(UUID exerciceId) {
        return monRole(exerciceId).filter(r -> r != RoleMembre.MEMBRE).isPresent();
    }

    public void exigerBureau(UUID exerciceId) {
        if (!estAuBureau(exerciceId)) {
            throw new AccesRefuseException(
                    "Seul le président ou le secrétaire du groupe de travail enregistre ses décisions.");
        }
    }
}
