package com.sodepa.erp.utils;


import com.sodepa.erp.share.AffectationPosteDto;
import com.sodepa.erp.share.PosteDto;
import com.sodepa.erp.user.application.outputs.HabilitationOutput;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Composant applicatif `UserManagementEnginePort` du système ERP SODEPA.
 */
public interface UserManagementEnginePort {
    record AuthContext(UserOutput user, Set<PosteDto> activePostes) {}

    UserOutput getUserById(UUID id);
    Set<PosteDto> getUserAllActivePosteByUserId(UUID id);
    Set<PosteDto> getUserAllPostByUserId(UUID id);
    Set<Permissions> resolveEffectivePermissions(UUID userId);

    /**
     * Permissions effectives du compte, comme si le profil donné ne lui
     * apportait rien, d'où qu'il vienne : attribution nommée, poste occupé ou
     * poste reçu par délégation (#221).
     * <p>
     * Sert à mesurer l'effet d'une modification de ce profil : ses droits
     * « après » sont ceux-ci plus les permissions proposées, et non ses droits
     * actuels, qui comptent encore l'ancienne version du profil.
     * </p>
     */
    Set<Permissions> resolveEffectivePermissionsSansProfil(UUID userId, UUID profilIgnore);

    /** Habilitations effectives du compte, chacune avec ses provenances, triées par code. */
    List<HabilitationOutput> resolveHabilitations(UUID userId);

    default AuthContext resolveAuthContext(UUID userId) {
        return new AuthContext(getUserById(userId), getUserAllActivePosteByUserId(userId));
    }

    default void evictAuthCache(UUID userId) {
        // Implémenté par les moteurs disposant d'un cache d'autorisation
    }
}
