package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.sodepa.erp.utils.Permissions.GET_FULL_USER_INFO;
import static com.sodepa.erp.utils.Permissions.INIT_UPDATE_USER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * Gouvernance IAM (lot 3) : la classe s'ouvrait avec l'une de quatre
 * permissions de gestion des comptes, le service en acceptait trois selon
 * qu'on lisait ou écrivait, et trois lectures n'en contrôlaient aucune.
 * Chaque méthode exige désormais la permission de sa route :
 * {@code GET_FULL_USER_INFO} pour lire, {@code INIT_UPDATE_USER} pour écrire.
 * <p>
 * Les dépôts sont laissés à {@code null} : un refus obtenu prouve que le
 * contrôle passe avant tout accès aux données.
 * </p>
 */
class IamGouvernancePermissionsTest {

    private final UtilsService utilsService = mock(UtilsService.class);
    private IamGouvernanceService iam;

    @BeforeEach
    void preparer() {
        iam = new IamGouvernanceService(null, null, null, null, null, null, null, null, null);
        ReflectionTestUtils.setField(iam, "utilsService", utilsService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("appelant", "jwt", List.of()));
    }

    @AfterEach
    void nettoyer() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        UUID id = UUID.randomUUID();
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("profils", new Cas(() -> iam.listerProfilsFonctionnels(), GET_FULL_USER_INFO));
        cas.put("profils d'un utilisateur", new Cas(() -> iam.listerAffectationsUtilisateur(id), GET_FULL_USER_INFO));
        cas.put("profils d'un poste", new Cas(() -> iam.listerProfilsDuPoste(id), GET_FULL_USER_INFO));
        cas.put("règles SoD", new Cas(() -> iam.listerReglesSod(), GET_FULL_USER_INFO));
        cas.put("audit des conflits SoD", new Cas(() -> iam.auditerConflitsSodUtilisateurs(), GET_FULL_USER_INFO));
        cas.put("création ou modification d'un profil", new Cas(() -> iam.creerOuMettreAJourProfil(null), INIT_UPDATE_USER));
        cas.put("affectation d'un profil", new Cas(
                () -> iam.affecterProfilAUtilisateur(id, "PROFIL_DG", null, null, null, null), INIT_UPDATE_USER));
        cas.put("rattachement à un poste", new Cas(() -> iam.rattacherProfilAuPoste(id, "PROFIL_DG"), INIT_UPDATE_USER));
        cas.put("détachement d'un poste", new Cas(() -> iam.detacherProfilDuPoste(id, "PROFIL_DG"), INIT_UPDATE_USER));
        cas.put("règle SoD", new Cas(() -> iam.creerRegleSod(null), INIT_UPDATE_USER));
        cas.put("revue des comptes", new Cas(() -> iam.executerRevueAutomatiqueComptesEtSortiesRh(), INIT_UPDATE_USER));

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
            verifyNoMoreInteractions(utilsService);
        });
        assertEquals(List.of(), ecarts);
    }

    @Test
    @DisplayName("sans session (seeder, revue nocturne), rien n'est contrôlé")
    void sansSessionAucunControle() {
        SecurityContextHolder.clearContext();
        assertThrows(NullPointerException.class, () -> iam.listerReglesSod());
        verifyNoMoreInteractions(utilsService);
    }

    private record Cas(Executable appel, Permissions permission) {
    }
}
