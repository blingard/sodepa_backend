package com.sodepa.erp.user.application.usecase;

import com.sodepa.erp.user.application.inputs.RechercheAnnuaireInput;
import com.sodepa.erp.user.application.outputs.AnnuaireUtilisateurOutput;
import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Cas d'utilisation de l'annuaire léger des comptes actifs.
 */
@Service
@RequiredArgsConstructor
public class RechercherAnnuaireUseCase implements UseCase<RechercheAnnuaireInput, PageRecord<AnnuaireUtilisateurOutput>> {

    private final UserAdapter userAdapter;

    @Override
    public PageRecord<AnnuaireUtilisateurOutput> execute(RechercheAnnuaireInput input) {
        return userAdapter.rechercherAnnuaire(input);
    }
}
