package com.sodepa.erp.user;

import com.sodepa.erp.user.infrastructure.adapter.ComptesSensibles;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Ce qui rend un compte sensible pour la remise d'un mot de passe provisoire (#224).
 */
class ComptesSensiblesTest {

    @Test
    @DisplayName("toute permission de validation, d'approbation, d'exécutoire ou de signature rend le compte sensible")
    void decisionsSensibles() {
        Arrays.stream(Permissions.values())
                .filter(p -> p.name().startsWith("VALIDATE_") || p.name().startsWith("SIGNER_")
                        || p.name().contains("APPROUVER_") || p.name().startsWith("RENDRE_EXECUTOIRE_"))
                .forEach(p -> assertTrue(ComptesSensibles.sensible(p), p.name()));
        assertTrue(ComptesSensibles.sensible(Permissions.VALIDER_RECLASSEMENT_DG));
        assertTrue(ComptesSensibles.sensible(Permissions.SIGN_DOCUMENT_GED));
    }

    @Test
    @DisplayName("l'administration des comptes et des accès rend le compte sensible")
    void administrationDesAcces() {
        for (Permissions p : List.of(Permissions.INIT_CREATE_USER, Permissions.INIT_UPDATE_USER,
                Permissions.VALIDATE_OR_REJECT_USER, Permissions.CREATE_AFFECTATION, Permissions.UPDATE_AFFECTATION,
                Permissions.CREATE_DELEGATION, Permissions.CREATE_POSTE)) {
            assertTrue(ComptesSensibles.sensible(p), p.name());
        }
    }

    @Test
    @DisplayName("la consultation et la saisie ne rendent pas le compte sensible")
    void consultationOrdinaire() {
        assertFalse(ComptesSensibles.sensible(Permissions.GET_FULL_USER_INFO));
        assertFalse(ComptesSensibles.sensible(Permissions.INIT_CREATE_ECRITURE));
        assertFalse(ComptesSensibles.sensible(null));
        assertEquals(List.of(), ComptesSensibles.permissionsSensibles(Set.of(Permissions.GET_FULL_USER_INFO)));
        assertEquals(List.of(), ComptesSensibles.permissionsSensibles(null));
    }

    @Test
    @DisplayName("les permissions sensibles d'un compte sont rendues triées, sans les autres")
    void permissionsTriees() {
        assertEquals(List.of("INIT_UPDATE_USER", "VALIDATE_LIQUIDATION"), ComptesSensibles.permissionsSensibles(
                Set.of(Permissions.VALIDATE_LIQUIDATION, Permissions.GET_FULL_USER_INFO, Permissions.INIT_UPDATE_USER)));
    }
}
