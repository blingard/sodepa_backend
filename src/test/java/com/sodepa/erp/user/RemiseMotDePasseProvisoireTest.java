package com.sodepa.erp.user;

import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.password.GenerateurMotDePasse;
import com.sodepa.erp.user.application.outputs.MotDePasseProvisoireOutput;
import com.sodepa.erp.user.infrastructure.adapter.MotDePasseProvisoireAdapter;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * #219 : un administrateur remet un mot de passe provisoire à un compte
 * jamais activé, jamais à un compte en service.
 */
class RemiseMotDePasseProvisoireTest {

    private final UserRepository comptes = mock(UserRepository.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final KeycloakProvisioningPort keycloak = mock(KeycloakProvisioningPort.class);
    private final GenerateurMotDePasse generateur = mock(GenerateurMotDePasse.class);
    private final MotDePasseProvisoireAdapter adaptateur =
            new MotDePasseProvisoireAdapter(comptes, utils, keycloak, generateur);

    private final UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID())
            .iam(UUID.randomUUID()).username("m.ewane").natureCompte(NatureCompte.HORS_EMPLOYE).actif(true).build();

    @Test
    @DisplayName("compte jamais activé : nouveau mot de passe provisoire, rendu une fois")
    void remise() {
        when(comptes.findById(compte.getId())).thenReturn(Optional.of(compte));
        when(keycloak.motDePasseADefinir(compte.getIam().toString())).thenReturn(true);
        when(generateur.generer()).thenReturn("Neuf#Provisoire8");

        MotDePasseProvisoireOutput sortie = adaptateur.remettre(compte.getId());

        assertEquals("m.ewane", sortie.username());
        assertEquals("Neuf#Provisoire8", sortie.motDePasseProvisoire());
        verify(keycloak).remettreMotDePasseProvisoire(compte.getIam().toString(), "Neuf#Provisoire8");
        assertFalse(sortie.toString().contains("Neuf#Provisoire8"), "le mot de passe ne doit pas aller au journal");
    }

    @Test
    @DisplayName("compte déjà activé : 409 COMPTE_DEJA_ACTIVE, mot de passe intact")
    void compteActive() {
        when(comptes.findById(compte.getId())).thenReturn(Optional.of(compte));
        when(keycloak.motDePasseADefinir(compte.getIam().toString())).thenReturn(false);

        ConflitMetierException e = assertThrows(ConflitMetierException.class, () -> adaptateur.remettre(compte.getId()));
        assertEquals("COMPTE_DEJA_ACTIVE", e.getCode());
        verify(keycloak, never()).remettreMotDePasseProvisoire(any(), any());
    }

    @Test
    @DisplayName("compte inconnu : 404")
    void compteInconnu() {
        UUID inconnu = UUID.randomUUID();
        when(comptes.findById(inconnu)).thenReturn(Optional.empty());
        assertThrows(RessourceIntrouvableException.class, () -> adaptateur.remettre(inconnu));
        verifyNoInteractions(keycloak);
    }

    @Test
    @DisplayName("sans INIT_UPDATE_USER : refus avant toute lecture")
    void sansHabilitation() {
        doThrow(new AccesRefuseException("refusé")).when(utils).hasPermission(Permissions.INIT_UPDATE_USER);
        assertThrows(AccesRefuseException.class, () -> adaptateur.remettre(compte.getId()));
        verifyNoInteractions(comptes, keycloak);
    }
}
