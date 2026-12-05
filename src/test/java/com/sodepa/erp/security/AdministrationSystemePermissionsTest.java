package com.sodepa.erp.security;

import com.sodepa.erp.audit.application.AuditConsultationService;
import com.sodepa.erp.authorisation.application.PermissionCatalogService;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.sodepa.erp.utils.Permissions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * Administration système (lot 3) : journaux d'audit globaux, paramètres système
 * et catalogue des permissions. Les journaux s'ouvraient avec l'une de quatre
 * permissions (dont la lecture des fiches utilisateur), la lecture des paramètres
 * et le catalogue avec toute session. Chaque méthode exige désormais la
 * permission de sa route.
 * <p>
 * Les sources de données sont laissées à {@code null} : un refus obtenu prouve
 * que le contrôle passe avant toute lecture ou écriture.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class AdministrationSystemePermissionsTest {

    @Mock
    private UtilsService utilsService;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        AuditConsultationService audit = new AuditConsultationService(null, null, utilsService);
        ParametreConfigurationService parametres = new ParametreConfigurationService(null, utilsService);
        PermissionCatalogService catalogue = new PermissionCatalogService(utilsService);
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("transactions archivées", new Cas(() -> audit.transactionsArchivees(100), AUDIT_GLOBAL_READ));
        cas.put("activités archivées", new Cas(() -> audit.activitesArchivees(100), AUDIT_GLOBAL_READ));
        cas.put("paramètres", new Cas(() -> parametres.listerTous(), SYSTEM_CONFIG));
        cas.put("paramètres d'une catégorie", new Cas(() -> parametres.listerParCategorie("PAIE"), SYSTEM_CONFIG));
        cas.put("modification d'un paramètre", new Cas(() -> parametres.modifierParametre("TAUX_CNPS", "4.2"), SYSTEM_CONFIG));
        cas.put("purge du cache", new Cas(() -> parametres.viderCache(), SYSTEM_CONFIG));
        cas.put("catalogue", new Cas(() -> catalogue.listAll(null), GET_FULL_USER_INFO));
        cas.put("catalogue par domaine", new Cas(() -> catalogue.listGroupedByDomain(), GET_FULL_USER_INFO));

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
            // L'auteur d'une modification n'est lu qu'une fois le contrôle passé.
            verifyNoMoreInteractions(utilsService);
        });
        assertEquals(List.of(), ecarts);
    }

    private record Cas(Executable appel, Permissions permission) {
    }
}
