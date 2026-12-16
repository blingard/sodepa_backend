package com.sodepa.erp.paie;

import com.sodepa.erp.paie.application.PaieService;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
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
 * Paie (lot 3) : les lectures s'ouvraient avec l'une de sept permissions de
 * paie, les bulletins de tous avec la lecture des fiches d'employé. Chaque
 * méthode du service exige désormais la permission de sa route.
 * <p>
 * Les dépôts sont laissés à {@code null} : un refus obtenu prouve que le
 * contrôle passe avant tout accès aux données.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class PaiePermissionsTest {

    @Mock
    private UtilsService utilsService;

    @InjectMocks
    private PaieService paie;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        UUID id = UUID.randomUUID();
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("périodes", new Cas(() -> paie.listerPeriodes(), VIEW_PAIE));
        cas.put("période", new Cas(() -> paie.getPeriodeById(id), VIEW_PAIE));
        cas.put("périodes pour en ouvrir une", new Cas(() -> paie.periodesPourOuverture(), CREATE_PERIODE_PAIE));
        cas.put("périodes pour une variable", new Cas(() -> paie.periodesPourVariable(), CREATE_VARIABLE_PAIE));
        cas.put("bulletins d'une période", new Cas(() -> paie.getBulletins(id, PageRequest.of(0, 20)), VIEW_PAIE));
        cas.put("bulletin", new Cas(() -> paie.getBulletinById(id), VIEW_PAIE));
        cas.put("DIPE", new Cas(() -> paie.genererDipe(id), VIEW_PAIE));
        cas.put("ouverture d'une période", new Cas(() -> paie.creerPeriode(null), CREATE_PERIODE_PAIE));
        cas.put("décision sur une période", new Cas(() -> paie.validateOrRejectPeriodePaie(null), VALIDATE_PERIODE_PAIE));
        cas.put("variable", new Cas(() -> paie.ajouterVariable(id, null), CREATE_VARIABLE_PAIE));
        cas.put("décision sur une variable", new Cas(() -> paie.validateOrRejectVariablePaie(null), VALIDATE_VARIABLE_PAIE));
        cas.put("calcul", new Cas(() -> paie.calculerPaie(id), CALCULATE_PAIE));
        cas.put("validation de la paie", new Cas(() -> paie.validerPaie(id), VALIDATE_PERIODE_PAIE));
        cas.put("clôture", new Cas(() -> paie.cloturerPeriode(id), CLOSE_PERIODE_PAIE));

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

    private record Cas(Executable appel, Permissions permission) {
    }
}
