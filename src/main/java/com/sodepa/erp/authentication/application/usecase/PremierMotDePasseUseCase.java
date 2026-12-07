package com.sodepa.erp.authentication.application.usecase;

import com.sodepa.erp.authentication.application.inputs.PremierMotDePasseInput;
import com.sodepa.erp.authentication.infrastructure.adapter.AuthenticationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Définit le premier mot de passe d'un compte et ouvre sa session (#219).
 */
@Service
@RequiredArgsConstructor
public class PremierMotDePasseUseCase implements UseCase<PremierMotDePasseInput, Map<String, Object>> {

    private final AuthenticationAdapter authenticationAdapter;

    @Override
    public Map<String, Object> execute(PremierMotDePasseInput input) {
        return authenticationAdapter.premierMotDePasse(
                input.username(), input.motDePasseProvisoire(), input.nouveauMotDePasse());
    }
}
