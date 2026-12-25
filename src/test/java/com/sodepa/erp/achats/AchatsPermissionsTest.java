package com.sodepa.erp.achats;

import com.sodepa.erp.achats.application.AchatsSecurityService;
import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.sodepa.erp.utils.Permissions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Achats & marchés (lot 3) : les routes n'avaient aucune annotation, et la portée sur
 * toutes les structures venait du code de poste {@code POSTE_DG} ou de
 * {@code WORKFLOW_SUPERVISION}. Sans affectation, l'absence d'unité ouvrait même toutes
 * les structures. Chaque méthode exige la permission de sa route ; la portée globale,
 * {@code ACHATS_TOUTES_STRUCTURES}.
 */
class AchatsPermissionsTest {

    @Nested
    @ExtendWith(MockitoExtension.class)
    @DisplayName("permission de chaque route")
    class PermissionDesRoutes {

        @Mock
        private AchatsSecurityService securityService;

        @InjectMocks
        private AchatsService service;

        @Test
        @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
        void chaqueMethodeRefuseSansSaPermission() {
            UUID id = UUID.randomUUID();
            Map<String, Cas> cas = new LinkedHashMap<>();
            cas.put("fournisseurs", new Cas(() -> service.listerFournisseurs(false), LIST_PROVIDERS));
            cas.put("fournisseurs à choisir", new Cas(() -> service.choisirFournisseur(), CREATE_FOLDER));
            cas.put("fournisseur", new Cas(() -> service.obtenirFournisseur(id), LIST_PROVIDERS));
            cas.put("nouveau fournisseur", new Cas(() -> service.creerFournisseur(null), CREATE_PROVIDER));
            cas.put("modification d'un fournisseur", new Cas(() -> service.modifierFournisseur(id, null), CREATE_PROVIDER));
            cas.put("décision sur un fournisseur", new Cas(() -> service.validateOrRejectFournisseur(null), VALIDATE_PROVIDER));
            cas.put("expressions de besoin", new Cas(() -> service.listerExpressionsBesoin(), LIST_EXPRESSIONS));
            cas.put("expression de besoin", new Cas(() -> service.obtenirExpressionBesoin(id), VIEW_EXPRESSION));
            cas.put("nouvelle expression", new Cas(() -> service.creerExpressionBesoin(null), CREATE_EXPRESSION));
            cas.put("modification d'une expression", new Cas(() -> service.modifierExpressionBesoin(id, null), UPDATE_EXPRESSION));
            cas.put("décision sur une expression", new Cas(() -> service.validateOrRejectExpressionBesoin(null), VALIDATE_EXPRESSION));
            cas.put("dossiers", new Cas(() -> service.listerDossiers(), LIST_FOLDERS));
            cas.put("dossier", new Cas(() -> service.obtenirDossier(id), VIEW_FOLDER));
            cas.put("nouveau dossier", new Cas(() -> service.creerDossier(null), CREATE_FOLDER));
            cas.put("décision sur un dossier", new Cas(() -> service.validateOrRejectMarcheDossier(null), VALIDATE_FOLDER));
            cas.put("proformas", new Cas(() -> service.enregistrerProformas(id, 3, null), UPDATE_FOLDER));
            cas.put("engagement budgétaire", new Cas(() -> service.engagerBudget(id, "60110"), ENGAGE_BUDGET));
            cas.put("engagement sur une ligne choisie", new Cas(() -> service.engagerBudget(id, null, id), ENGAGE_BUDGET));
            cas.put("notification", new Cas(() -> service.notifierFournisseur(id, null, null), NOTIFY_PROVIDER));
            cas.put("réceptions", new Cas(() -> service.listerReceptions(), LIST_RECEPTIONS));
            cas.put("procès-verbal de réception", new Cas(() -> service.enregistrerPvReception(null), CREATE_RECEPTION));
            cas.put("décision sur une réception", new Cas(() -> service.validateOrRejectPvReception(null), VALIDATE_RECEPTION));
            cas.put("liquidation", new Cas(() -> service.liquiderFacture(id, "F-1", BigDecimal.ONE), LIQUIDATE_INVOICE));
            cas.put("décision sur une liquidation", new Cas(() -> service.validateOrRejectLiquidationFacture(null), VALIDATE_LIQUIDATION));

            doThrow(new AccesRefuseException("refus")).when(securityService).checkPermission(any());
            List<String> ecarts = new ArrayList<>();
            cas.forEach((nom, c) -> {
                clearInvocations(securityService);
                Throwable refus = assertThrows(Throwable.class, c.appel(), nom);
                if (!(refus instanceof AccesRefuseException)) {
                    ecarts.add(nom + " : " + refus.getClass().getSimpleName() + " au lieu d'un refus");
                    return;
                }
                verify(securityService).checkPermission(c.permission());
            });
            assertEquals(List.of(), ecarts);
        }
    }

    @Nested
    @ExtendWith(MockitoExtension.class)
    @DisplayName("périmètre sur les structures")
    class Perimetre {

        @Mock
        private UtilsService utilsService;

        @Mock
        private AffectationPosteRepository affectations;

        @Mock
        private MarcheDossierRepository dossiers;

        private final UUID moi = UUID.randomUUID();

        private AchatsSecurityService securite() {
            return new AchatsSecurityService(utilsService, affectations, dossiers, null, null, null, null);
        }

        private void connecte(Permissions... permissions) {
            when(utilsService.getCurrentUserData()).thenReturn(new UserData("moi", "Moi", moi.toString(), Set.of(),
                    "moi@sodepa.cm", Set.of(permissions), "s", "j", UUID.randomUUID().toString(), Set.of()));
        }

        private void affecte(String codePoste, String chemin) {
            UniteOrganisationnelleEntity unite = UniteOrganisationnelleEntity.builder().materializedPath(chemin).build();
            PosteEntity poste = PosteEntity.builder().codePoste(codePoste).uniteOrganisationnelle(unite).build();
            when(affectations.findByEmployeUtilisateurIdAndStatut(moi, StatutAffectation.ACTIF))
                    .thenReturn(List.of(AffectationPosteEntity.builder().poste(poste).build()));
        }

        private static UniteOrganisationnelleEntity unite(String chemin) {
            return UniteOrganisationnelleEntity.builder().materializedPath(chemin).build();
        }

        @Test
        @DisplayName("ACHATS_TOUTES_STRUCTURES donne la portée sur toutes les structures")
        void permissionGlobale() {
            connecte(LIST_FOLDERS, ACHATS_TOUTES_STRUCTURES);

            AchatsSecurityService.Perimetre perimetre = securite().perimetre();

            assertTrue(perimetre.global());
            assertTrue(securite().hasAccessToUnite(unite("/CA/DG/DPC/")));
            verifyNoInteractions(affectations);
        }

        @Test
        @DisplayName("le poste de DG et la supervision des circuits ne donnent plus la portée globale")
        void plusDePasseDroit() {
            connecte(LIST_FOLDERS, WORKFLOW_SUPERVISION);
            affecte("POSTE_DG", "/CA/DG/");

            AchatsSecurityService.Perimetre perimetre = securite().perimetre();

            assertFalse(perimetre.global());
            assertEquals("/CA/DG/", perimetre.chemin());
        }

        @Test
        @DisplayName("sans portée globale, le périmètre est le sous-arbre de l'unité d'affectation")
        void sousArbreDeSonUnite() {
            connecte(LIST_FOLDERS);
            affecte("POSTE_SD_FBM", "/CA/DG/DAF/");

            AchatsSecurityService securite = securite();

            assertTrue(securite.hasAccessToUnite(unite("/CA/DG/DAF/SDFBM/")));
            assertFalse(securite.hasAccessToUnite(unite("/CA/DG/DPC/")));
        }

        @Test
        @DisplayName("sans affectation, aucune structure n'est accessible (l'absence d'unité ouvrait tout)")
        void sansAffectationRien() {
            connecte(LIST_FOLDERS);
            when(affectations.findByEmployeUtilisateurIdAndStatut(moi, StatutAffectation.ACTIF)).thenReturn(List.of());

            AchatsSecurityService securite = securite();

            assertTrue(securite.perimetre().aucun());
            assertFalse(securite.hasAccessToUnite(unite("/CA/DG/DPC/")));
        }

        @Test
        @DisplayName("sans affectation, la liste des dossiers est vide et la base n'est pas lue")
        void listeVideSansAffectation() {
            AchatsSecurityService securite = org.mockito.Mockito.mock(AchatsSecurityService.class);
            when(securite.perimetre()).thenReturn(new AchatsSecurityService.Perimetre(false, null));
            AchatsService service = new AchatsService(securite, null, null, null, dossiers, null, null, null, null,
                    null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);

            assertEquals(List.of(), service.listerDossiers());
            verifyNoInteractions(dossiers);
        }
    }

    private record Cas(Executable appel, Permissions permission) {
    }
}
