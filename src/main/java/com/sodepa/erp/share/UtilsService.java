package com.sodepa.erp.share;

import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Service métier d'application implémentant la logique et les règles de gestion pour `UtilsService` au sein de la SODEPA.
 */
@Component
public class UtilsService {

    /**
     * Conservé uniquement pour compatibilité transitoire : aucun compte ne bénéficie
     * de passe-droit par nom d'utilisateur (toutes les décisions reposent sur les permissions en base).
     */
    public boolean isAdmin() {
        getCurrentUser().getUserData().orElseThrow(() -> new NonAuthentifieException("Profil utilisateur introuvable."));
        return false;
    }

    public boolean isSuperviseurOuAdmin(EmployeEntity employe, UserData userDate) {
        return userDate != null
                && userDate.permissions() != null
                && userDate.permissions().contains(Permissions.WORKFLOW_SUPERVISION);
    }

    /**
     * Utilisateur courant, tel que le filtre JWT l'a posé dans le contexte.
     *
     * <p>
     * Les échecs sont des refus d'authentification, non des pannes : ils
     * remontent en 401 pour que le client sache qu'il doit se reconnecter, au
     * lieu du 500 indéchiffrable rendu jusqu'ici.
     * </p>
     */
    public CurrentUserAuthenticationToken getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null) {
            throw new NonAuthentifieException("Aucune authentification dans le contexte de sécurité.");
        }

        if (!(authentication instanceof CurrentUserAuthenticationToken currentUserAuth)) {
            throw new NonAuthentifieException(
                    "Jeton d'authentification inattendu : " + authentication.getClass().getSimpleName());
        }

        if (currentUserAuth.getUserData().isEmpty()) {
            throw new NonAuthentifieException("Profil utilisateur absent du contexte d'authentification.");
        }

        return currentUserAuth;
    }

    public UserData getCurrentUserData() {
        return getCurrentUser().getUserData().orElseThrow(
                () -> new NonAuthentifieException("Profil utilisateur introuvable."));
    }

    /**
     * Exige une habilitation, et rend un refus lisible si elle manque.
     *
     * <p>
     * Le message nomme l'habilitation attendue : sans elle, le diagnostic d'un
     * 403 obligeait à relire le code pour deviner laquelle était en cause.
     * </p>
     */
    public void hasPermission(Permissions permissions) {
        CurrentUserAuthenticationToken currentUserAuthenticationToken = getCurrentUser();
        UserData ud = currentUserAuthenticationToken.getUserData().orElseThrow(
                () -> new NonAuthentifieException("Profil utilisateur introuvable."));
        if (ud.permissions() != null && ud.permissions().contains(permissions)) {
            return;
        }
        throw new AccesRefuseException(
                "Habilitation requise pour cette opération : " + permissions.name());
    }

    /**
     * Exige au moins une des habilitations fournies (logique OU).
     */
    public void hasAnyPermission(Permissions... requiredPermissions) {
        CurrentUserAuthenticationToken currentUserAuthenticationToken = getCurrentUser();
        UserData ud = currentUserAuthenticationToken.getUserData().orElseThrow(
                () -> new NonAuthentifieException("Profil utilisateur introuvable."));
        if (ud.permissions() != null && requiredPermissions != null) {
            for (Permissions p : requiredPermissions) {
                if (p != null && ud.permissions().contains(p)) {
                    return;
                }
            }
        }
        throw new AccesRefuseException(
                "Habilitation insuffisante pour cette opération.");
    }

    /**
     * Vérifie de façon non-bloquante si l'utilisateur authentifié détient au moins une des permissions fournies.
     */
    public boolean detientUnePermission(Permissions... requiredPermissions) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof CurrentUserAuthenticationToken currentUserAuth)) {
            return false;
        }
        UserData ud = currentUserAuth.getUserData().orElse(null);
        if (ud == null || ud.permissions() == null || requiredPermissions == null) {
            return false;
        }
        for (Permissions p : requiredPermissions) {
            if (p != null && ud.permissions().contains(p)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Retourne l'identifiant UUID de l'utilisateur authentifié, ou {@code null} si absent (contexte batch/test).
     */
    public java.util.UUID getCurrentUserIdOrNull() {
        try {
            UserData ud = getCurrentUserData();
            return ud != null && ud.userId() != null ? java.util.UUID.fromString(ud.userId()) : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Absence ou invalidité du contexte d'authentification. */
    private static class NonAuthentifieException
            extends com.sodepa.erp.share.erreurs.ApiException {
        NonAuthentifieException(String message) {
            super(org.springframework.http.HttpStatus.UNAUTHORIZED, "NON_AUTHENTIFIE", message);
        }
    }
}
