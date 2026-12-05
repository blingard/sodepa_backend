package com.sodepa.erp.fiscalite;

import com.sodepa.erp.fiscalite.application.FiscaliteService;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Fiscalité (lot 3) : les lectures ne contrôlaient rien, les écritures
 * acceptaient des permissions du plan comptable ou de la clôture budgétaire.
 * Chaque méthode exige désormais celle de sa route : VIEW_FISCALITE,
 * MANAGE_FISCALITE ou MANAGE_SEUIL_GESTION.
 * <p>
 * Les dépôts sont laissés à {@code null} : un refus obtenu prouve que le
 * contrôle passe avant tout accès aux données.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class FiscalitePermissionsTest {

    @Mock private UtilsService utilsService;

    @InjectMocks private FiscaliteService fiscalite;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        LocalDate date = LocalDate.of(2026, 12, 5);
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("taxes", new Cas(() -> fiscalite.listerTaxesActives(), Permissions.VIEW_FISCALITE));
        cas.put("historique d'une taxe", new Cas(() -> fiscalite.consulterHistoriqueTaxe("TVA"), Permissions.VIEW_FISCALITE));
        cas.put("taxe applicable", new Cas(() -> fiscalite.resoudreTaxeApplicable("TVA", date), Permissions.VIEW_FISCALITE));
        cas.put("simulation", new Cas(() -> fiscalite.simulerCalculFiscal(BigDecimal.TEN, "REEL", date), Permissions.VIEW_FISCALITE));
        cas.put("régimes", new Cas(() -> fiscalite.listerRegimesFiscaux(), Permissions.VIEW_FISCALITE));
        cas.put("seuils", new Cas(() -> fiscalite.listerSeuilsActifs("ACHATS"), Permissions.VIEW_FISCALITE));
        cas.put("historique d'un seuil", new Cas(() -> fiscalite.consulterHistoriqueSeuil("S1"), Permissions.VIEW_FISCALITE));
        cas.put("seuil applicable", new Cas(() -> fiscalite.resoudreSeuilParCodeEtDate("S1", date), Permissions.VIEW_FISCALITE));
        cas.put("seuil d'un montant", new Cas(() -> fiscalite.resoudreSeuilPourDomaineEtMontant("ACHATS", BigDecimal.TEN, date), Permissions.VIEW_FISCALITE));
        cas.put("taxe", new Cas(() -> fiscalite.enregistréerOuRevisionnerTaxe(null), Permissions.MANAGE_FISCALITE));
        cas.put("régime", new Cas(() -> fiscalite.creerRegimeFiscal(null), Permissions.MANAGE_FISCALITE));
        cas.put("seuil", new Cas(() -> fiscalite.enregistréerOuRevisionnerSeuil(null), Permissions.MANAGE_SEUIL_GESTION));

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
