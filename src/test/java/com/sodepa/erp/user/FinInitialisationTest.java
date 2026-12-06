package com.sodepa.erp.user;

import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.infrastructure.adapter.FinInitialisationAdapter;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static com.sodepa.erp.utils.Permissions.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * RG-HAB-011 : seule une racine termine l'initialisation, et seulement quand
 * deux employés actifs distincts peuvent, pour chaque circuit indispensable,
 * l'un soumettre et l'autre valider. Sinon les racines restent actives.
 */
class FinInitialisationTest {

    private final UserRepository userRepo = mock(UserRepository.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final UserManagementEnginePort moteur = mock(UserManagementEnginePort.class);
    private final KeycloakProvisioningPort keycloak = mock(KeycloakProvisioningPort.class);
    private final FinInitialisationAdapter fin = new FinInitialisationAdapter(userRepo, utils, moteur, keycloak);

    private UtilisateurEntity maker;
    private UtilisateurEntity checker;
    private final List<UtilisateurEntity> employes = new ArrayList<>();

    @BeforeEach
    void preparer() {
        maker = racine("admin_maker");
        checker = racine("admin_checker");
        when(utils.getCurrentUserIdOrNull()).thenReturn(maker.getId());
        when(userRepo.findByNatureCompteAndActifTrue(NatureCompte.EMPLOYE)).thenReturn(employes);
    }

    private UtilisateurEntity racine(String username) {
        UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID()).username(username)
                .natureCompte(NatureCompte.HORS_EMPLOYE).actif(true).build();
        when(userRepo.findById(compte.getId())).thenReturn(Optional.of(compte));
        when(userRepo.findByUsername(username)).thenReturn(Optional.of(compte));
        return compte;
    }

    private void employe(Permissions... droits) {
        UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID()).username("employe" + employes.size())
                .natureCompte(NatureCompte.EMPLOYE).actif(true).build();
        employes.add(compte);
        when(moteur.resolveEffectivePermissions(compte.getId())).thenReturn(EnumSet.copyOf(Arrays.asList(droits)));
    }

    @Test
    @DisplayName("un compte qui n'est pas racine ne termine pas l'initialisation (403)")
    void reserveeAuxRacines() {
        UUID drh = UUID.randomUUID();
        when(utils.getCurrentUserIdOrNull()).thenReturn(drh);
        when(userRepo.findById(drh)).thenReturn(Optional.of(UtilisateurEntity.builder().id(drh).username("gustave.dooh")
                .natureCompte(NatureCompte.EMPLOYE).build()));

        assertThrows(AccesRefuseException.class, fin::terminer);
        assertTrue(maker.isActif());
    }

    @Test
    @DisplayName("sans relais, refus (409) avec les circuits sans relais, et les racines restent actives")
    void refusSansRelais() {
        // Un seul employé détient tout : il ne peut pas valider ce qu'il soumet.
        employe(INIT_CREATE_USER, INIT_UPDATE_USER, VALIDATE_OR_REJECT_USER, CREATE_AFFECTATION, VALIDATE_AFFECTATION);

        ConflitMetierException refus = assertThrows(ConflitMetierException.class, fin::terminer);

        assertEquals("RELAIS_INCOMPLET", refus.getCode());
        assertEquals(List.of("Création des comptes", "Modification des comptes", "Affectation aux postes"),
                refus.getDetails().get("circuitsSansRelais"));
        assertTrue(maker.isActif());
        assertTrue(checker.isActif());
        verifyNoInteractions(keycloak);
    }

    @Test
    @DisplayName("un relais par circuit : les deux racines sont désactivées, en base et dans Keycloak")
    void desactiveLesRacines() {
        employe(INIT_CREATE_USER, INIT_UPDATE_USER, CREATE_AFFECTATION);
        employe(VALIDATE_OR_REJECT_USER, VALIDATE_AFFECTATION);

        assertEquals(List.of("admin_checker", "admin_maker"), fin.terminer().comptesDesactives());

        assertFalse(maker.isActif());
        assertFalse(checker.isActif());
        verify(keycloak).setUserActive("admin_maker", false);
        verify(keycloak).setUserActive("admin_checker", false);
        verify(keycloak, never()).setUserActive(anyString(), eq(true));
        verify(moteur).evictAuthCache(maker.getId());
        verify(keycloak, times(2)).setUserActive(anyString(), anyBoolean());
    }
}
