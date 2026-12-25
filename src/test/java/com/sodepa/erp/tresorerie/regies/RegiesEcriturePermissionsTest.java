package com.sodepa.erp.tresorerie.regies;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.tresorerie.regies.application.RegiesTresorerieService;
import com.sodepa.erp.tresorerie.regies.presentation.rest.RegiesTresorerieRestController;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.sodepa.erp.utils.Permissions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * Écritures des régies (lot 3) : les quatre routes de demande et de décision
 * n'avaient pas d'annotation, seul le service contrôlait. La route exige
 * désormais la permission que le service contrôle, et une seule.
 * <p>
 * Une table relie chaque route à sa méthode de service et à sa permission ;
 * les dépendances du service sont laissées à {@code null} : un refus obtenu
 * prouve que le contrôle passe avant tout accès aux données.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class RegiesEcriturePermissionsTest {

    @Mock
    private UtilsService utilsService;

    private record Cas(String route, Permissions permission, Executable appel) {
    }

    private List<Cas> table(RegiesTresorerieService service) {
        return List.of(
                new Cas("creerDemandeApprovisionnement", CREATE_APPROVISIONNEMENT, () -> service.creerDemandeApprovisionnement(null)),
                new Cas("validateOrRejectApprovisionnement", VALIDATE_APPROVISIONNEMENT, () -> service.validateOrRejectApprovisionnement(null)),
                new Cas("enregistrerDepense", CREATE_DEPENSE_REGIE, () -> service.enregistrerDepense(null)),
                new Cas("validateOrRejectDepense", VALIDATE_DEPENSE_REGIE, () -> service.validateOrRejectDepense(null)),
                new Cas("verifierCreationApprovisionnement", CREATE_APPROVISIONNEMENT, () -> service.verifierCreationApprovisionnement(null)),
                new Cas("verifierCreationDepense", CREATE_DEPENSE_REGIE, () -> service.verifierCreationDepense(null)));
    }

    @Test
    @DisplayName("chaque route d'écriture exige la seule permission que son service contrôle")
    void routeEtServiceExigentLaMemePermission() {
        RegiesTresorerieService service = new RegiesTresorerieService(null, null, null, null, null,
                utilsService, new ObjectMapper(), null, null, null, null);
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(any());
        List<String> ecarts = new ArrayList<>();
        for (Cas cas : table(service)) {
            Method route = Arrays.stream(RegiesTresorerieRestController.class.getMethods())
                    .filter(m -> m.getName().equals(cas.route())).findFirst().orElseThrow();
            PreAuthorize annotation = route.getAnnotation(PreAuthorize.class);
            String attendu = "hasAuthority('" + cas.permission().name() + "')";
            if (annotation == null || !attendu.equals(annotation.value())) {
                ecarts.add(cas.route() + " : " + (annotation == null ? "sans annotation" : annotation.value()));
            }
            clearInvocations(utilsService);
            assertThrows(AccesRefuseException.class, cas.appel(), cas.route());
            verify(utilsService).hasPermission(cas.permission());
        }
        assertEquals(List.of(), ecarts);
    }
}
