package com.sodepa.erp.share.doublons;

import com.sodepa.erp.share.erreurs.ApiException;
import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * Une création refusée, ou à confirmer : la réponse porte tous les constats,
 * sous {@code details.constats}, pour que le formulaire les place sous leurs
 * champs.
 *
 * <p>409 dès qu'un doublon est en cause (l'état du système s'y oppose), 400
 * pour une saisie qui ne peut pas aboutir (référence inconnue, règle métier).
 * Le code est celui du premier refus, ou {@code DOUBLON_PROBABLE} quand seule
 * une confirmation manque.</p>
 */
public class CreationContesteeException extends ApiException {

    private final transient VerificationCreation verification;

    public CreationContesteeException(VerificationCreation verification) {
        super(statut(verification), premier(verification).code(), message(verification),
                Map.of("constats", verification.constats()));
        this.verification = verification;
    }

    public VerificationCreation getVerification() {
        return verification;
    }

    private static Constat premier(VerificationCreation v) {
        return v.constats().stream().filter(Constat::bloquant).findFirst()
                .orElseGet(() -> v.constats().getFirst());
    }

    private static HttpStatus statut(VerificationCreation v) {
        return v.constats().stream().anyMatch(Constat::estUnDoublon) ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
    }

    private static String message(VerificationCreation v) {
        Constat c = premier(v);
        return c.bloquant() ? c.message()
                : c.message() + " Confirmez qu'il ne s'agit pas d'un doublon en indiquant un motif.";
    }
}
