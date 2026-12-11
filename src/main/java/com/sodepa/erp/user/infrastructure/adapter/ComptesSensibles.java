package com.sodepa.erp.user.infrastructure.adapter;

import com.sodepa.erp.utils.Permissions;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Ce qui rend un compte « sensible » pour la remise d'un mot de passe
 * provisoire (#224).
 *
 * <p>Celui qui connaît le mot de passe provisoire d'un compte peut définir à
 * sa place le mot de passe définitif, et agir sous son nom. Sur un compte qui
 * valide, approuve ou signe, ou qui administre les accès, il contournerait
 * ainsi les quatre yeux : auteur sous son nom, valideur sous celui de l'autre.
 * La remise y passe donc par un second administrateur.</p>
 *
 * <p>Le classement suit le nom des permissions plutôt qu'une liste figée :
 * une permission de validation ajoutée demain ({@code VALIDATE_…}) rend le
 * compte sensible sans qu'il faille penser à la reporter ici. Dans le doute,
 * mieux vaut un second administrateur de trop qu'un de moins.</p>
 */
public final class ComptesSensibles {

    /** Préfixes des permissions qui valident, approuvent, rendent exécutoire ou signent. */
    static final List<String> PREFIXES_DECISION = List.of(
            "VALIDATE_", "VALIDER_", "APPROUVER_", "INIT_APPROUVER_", "RENDRE_EXECUTOIRE_", "SIGNER_", "SIGN_");

    /** Permissions qui administrent les comptes et les accès : qui les tient peut s'en donner d'autres. */
    static final Set<Permissions> ADMINISTRATION_DES_ACCES = EnumSet.of(
            Permissions.INIT_CREATE_USER,
            Permissions.INIT_UPDATE_USER,
            Permissions.VALIDATE_OR_REJECT_USER,
            Permissions.CREATE_AFFECTATION,
            Permissions.UPDATE_AFFECTATION,
            Permissions.CREATE_DELEGATION,
            Permissions.CREATE_POSTE);

    private ComptesSensibles() {
    }

    /** La permission rend-elle sensible le compte qui la tient ? */
    public static boolean sensible(Permissions permission) {
        if (permission == null) {
            return false;
        }
        if (ADMINISTRATION_DES_ACCES.contains(permission)) {
            return true;
        }
        String nom = permission.name();
        return PREFIXES_DECISION.stream().anyMatch(nom::startsWith);
    }

    /**
     * Permissions sensibles parmi celles d'un compte, triées : vide pour un
     * compte ordinaire. Le valideur voit ainsi pourquoi la remise lui revient.
     */
    public static List<String> permissionsSensibles(Collection<Permissions> permissions) {
        if (permissions == null) {
            return List.of();
        }
        return permissions.stream()
                .filter(ComptesSensibles::sensible)
                .map(Permissions::name)
                .sorted()
                .toList();
    }
}
