package com.sodepa.erp.user.application.outputs;

import java.util.UUID;

/**
 * Issue d'une remise de mot de passe provisoire à un compte jamais activé
 * (#219, #224).
 *
 * <ul>
 *   <li>{@code REMIS} : le mot de passe est en place. Il est soit rendu ici,
 *       une seule fois, à celui qui le transmettra au titulaire, soit envoyé
 *       au titulaire par courriel ({@code envoyeParCourriel}), et alors
 *       personne d'autre ne le voit ;</li>
 *   <li>{@code SOUMIS} : le compte est sensible, la remise attend un second
 *       administrateur ({@code requestId}) ; aucun mot de passe n'est encore
 *       tiré ;</li>
 *   <li>{@code REJETE} : le second administrateur a refusé la remise.</li>
 * </ul>
 *
 * @param statut               {@code REMIS}, {@code SOUMIS} ou {@code REJETE}
 * @param compteId             compte visé
 * @param username             nom d'utilisateur du compte
 * @param motDePasseProvisoire mot de passe à transmettre, ou {@code null}
 *                             (soumis, rejeté, ou envoyé par courriel)
 * @param envoyeParCourriel    le mot de passe part au titulaire par courriel
 * @param requestId            demande de remise, pour un compte sensible
 */
public record RemiseMotDePasseOutput(
        StatutRemise statut,
        UUID compteId,
        String username,
        String motDePasseProvisoire,
        boolean envoyeParCourriel,
        UUID requestId
) {

    /** Où en est la remise. */
    public enum StatutRemise { REMIS, SOUMIS, REJETE }

    /** Le mot de passe ne doit finir dans aucun journal. */
    @Override
    public String toString() {
        return "RemiseMotDePasseOutput[statut=" + statut + ", compteId=" + compteId + ", username=" + username
                + ", envoyeParCourriel=" + envoyeParCourriel + ", requestId=" + requestId + "]";
    }
}
