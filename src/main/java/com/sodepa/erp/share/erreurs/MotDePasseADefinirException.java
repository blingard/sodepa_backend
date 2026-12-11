package com.sodepa.erp.share.erreurs;

import org.springframework.http.HttpStatus;

/**
 * Le compte existe et le mot de passe présenté est le bon, mais c'est un mot
 * de passe provisoire : il faut en définir un avant toute connexion (#219).
 *
 * <p>403 et non 401 : le front ne doit ni redemander les identifiants ni
 * tenter un rafraîchissement, mais ouvrir l'écran « Définissez votre mot de
 * passe ». Keycloak ne rend ce refus qu'après avoir vérifié le mot de passe :
 * il ne révèle donc rien à qui ne le connaît pas.</p>
 */
public class MotDePasseADefinirException extends ApiException {

    public MotDePasseADefinirException() {
        super(HttpStatus.FORBIDDEN, "MOT_DE_PASSE_A_DEFINIR",
                "Définissez votre mot de passe pour activer votre compte.");
    }
}
