package com.sodepa.erp.user;

import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.sodepa.erp.utils.Permissions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * Comptes utilisateurs (lot 3) : la lecture des fiches complètes s'ouvrait
 * avec l'une de quatre permissions, et sa propre fiche sans aucune. Chaque
 * méthode de l'adaptateur exige désormais la permission de sa route ; sa
 * propre fiche se lit par {@code /profile}.
 * <p>
 * Les dépendances autres que {@link UtilsService} sont laissées à
 * {@code null} : un refus obtenu prouve que le contrôle passe avant tout
 * accès aux données, au workflow ou à Keycloak.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class UserPermissionsTest {

    @Mock
    private UtilsService utilsService;

    @InjectMocks
    private UserAdapter adaptateur;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        UUID id = UUID.randomUUID();
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("liste des comptes", new Cas(() -> adaptateur.getPage(PageRequest.of(0, 20), null), GET_FULL_USER_INFO));
        cas.put("recherche", new Cas(() -> adaptateur.search(null), GET_FULL_USER_INFO));
        cas.put("fiche d'un compte", new Cas(() -> adaptateur.getUserOutputById(id), GET_FULL_USER_INFO));
        cas.put("demandes en attente", new Cas(() -> adaptateur.findPendingRequests(PageRequest.of(0, 20)), VALIDATE_OR_REJECT_USER));
        cas.put("création", new Cas(() -> adaptateur.initCreateUser(null), INIT_CREATE_USER));
        cas.put("modification", new Cas(() -> adaptateur.initUpdateUser(null), INIT_UPDATE_USER));
        cas.put("photo d'un autre", new Cas(() -> adaptateur.initChangePhoto(null), INIT_UPDATE_USER));
        cas.put("habilitations d'un compte", new Cas(() -> adaptateur.habilitations(id), GET_FULL_USER_INFO));
        cas.put("décision", new Cas(() -> adaptateur.validateOrReject(null), VALIDATE_OR_REJECT_USER));

        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(any());
        List<String> ecarts = new ArrayList<>();
        cas.forEach((nom, c) -> {
            clearInvocations(utilsService);
            Throwable refus = assertThrows(Throwable.class, c.appel(), nom);
            if (!(refus instanceof AccesRefuseException)) {
                ecarts.add(nom + " : " + refus.getClass().getSimpleName() + " au lieu d'un refus");
                return;
            }
            verify(utilsService).hasPermission(c.permission());
        });
        assertEquals(List.of(), ecarts);
    }

    @Test
    @DisplayName("sa propre fiche n'échappe plus à la permission : elle se lit par /profile")
    void saPropreFicheParIdExigeLaPermission() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(any());
        assertThrows(AccesRefuseException.class, () -> adaptateur.getUserOutputById(UUID.randomUUID()));
        verify(utilsService).hasPermission(GET_FULL_USER_INFO);
    }

    private record Cas(Executable appel, Permissions permission) {
    }
}
