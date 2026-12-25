package com.sodepa.erp.paie;

import com.sodepa.erp.achats.DoublonsAchatsTest;
import com.sodepa.erp.paie.application.PaieService;
import com.sodepa.erp.paie.presentation.responses.EmployeSaisissableResponse;
import com.sodepa.erp.paie.presentation.rest.PaieRestController;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * {@code GET /api/paie/employes-saisissables} : la saisie d'une variable de
 * paie choisit un employé sans {@code LIST_EMPLOYE}. Permission
 * {@code CREATE_VARIABLE_PAIE} seule ; identité seule ; au plus 50 ; recherche
 * normalisée, jokers LIKE échappés.
 */
class EmployesSaisissablesPaieTest {

    private final EmployeRepository employes = mock(EmployeRepository.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final PaieService service = DoublonsAchatsTest.construire(PaieService.class, employes, utils);

    @Test
    @DisplayName("recherche normalisée et échappée, limite 50, permission CREATE_VARIABLE_PAIE, identité seule")
    void rechercheBornee() {
        UUID id = UUID.randomUUID();
        when(employes.saisissablesEnPaie("mbarga jean", 50))
                .thenReturn(List.<Object[]>of(new Object[]{id.toString(), "SDP-0001", "MBARGA", "Jean"}));

        List<EmployeSaisissableResponse> trouves = service.employesSaisissables("  MBARGA   Jéan ");

        assertEquals(List.of(new EmployeSaisissableResponse(id, "SDP-0001", "MBARGA", "Jean")), trouves);
        verify(utils).hasPermission(Permissions.CREATE_VARIABLE_PAIE);

        service.employesSaisissables("50%_a\\b");
        verify(employes).saisissablesEnPaie("50\\%\\_a\\\\b", 50);
        service.employesSaisissables(null);
        verify(employes).saisissablesEnPaie("", 50);
        assertEquals(50, PaieService.MAX_EMPLOYES_SAISISSABLES);
    }

    @Test
    @DisplayName("la réponse ne porte que id, matricule, nom, prénom")
    void aucuneAutreDonneePersonnelle() {
        assertEquals(List.of("id", "matricule", "nom", "prenom"),
                Arrays.stream(EmployeSaisissableResponse.class.getRecordComponents()).map(RecordComponent::getName).toList());
    }

    @Test
    @DisplayName("route GET /employes-saisissables sous la seule permission CREATE_VARIABLE_PAIE")
    void route() throws NoSuchMethodException {
        var methode = PaieRestController.class.getMethod("employesSaisissables", String.class);
        assertArrayEquals(new String[]{"/employes-saisissables"}, methode.getAnnotation(GetMapping.class).value());
        assertEquals("hasAuthority('CREATE_VARIABLE_PAIE')", methode.getAnnotation(PreAuthorize.class).value());
    }
}
