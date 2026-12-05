package com.sodepa.erp.pastoral;

import com.sodepa.erp.pastoral.application.CheptelService;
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
 * Cheptel (lot 3) : les lectures étaient ouvertes à toute session. Chaque
 * méthode du service exige désormais la permission de sa route,
 * {@code VIEW_CHEPTEL} pour lire.
 * <p>
 * Les dépôts sont laissés à {@code null} : un refus obtenu prouve que le
 * contrôle passe avant tout accès aux données.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class CheptelPermissionsTest {

    @Mock
    private UtilsService utilsService;

    @InjectMocks
    private CheptelService cheptel;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        UUID id = UUID.randomUUID();
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("ranches", new Cas(() -> cheptel.listerRanches(), VIEW_CHEPTEL));
        cas.put("catégories", new Cas(() -> cheptel.listerCategories(), VIEW_CHEPTEL));
        cas.put("bovins", new Cas(() -> cheptel.listerBovins(null, null, PageRequest.of(0, 20)), VIEW_CHEPTEL));
        cas.put("bovin", new Cas(() -> cheptel.obtenirBovin(id), VIEW_CHEPTEL));
        cas.put("inventaires", new Cas(() -> cheptel.listerHerdCompositions(2026), VIEW_CHEPTEL));
        cas.put("tableau de bord", new Cas(() -> cheptel.obtenirTableauBord(), VIEW_CHEPTEL));
        cas.put("naissance", new Cas(() -> cheptel.enregistrerNaissance(null), CREATE_BOVIN));
        cas.put("pesée", new Cas(() -> cheptel.enregistrerPesee(null), UPDATE_BOVIN));
        cas.put("reclassement", new Cas(() -> cheptel.enregistrerChangementCategorie(null), CREATE_MOUVEMENT_CHEPTEL));
        cas.put("transfert", new Cas(() -> cheptel.enregistrerTransfertRanch(null), CREATE_MOUVEMENT_CHEPTEL));
        cas.put("sortie", new Cas(() -> cheptel.enregistrerSortie(null), CREATE_SORTIE_CHEPTEL));
        cas.put("décision sur un bovin", new Cas(() -> cheptel.validateOrRejectBovin(null), VALIDATE_BOVIN));
        cas.put("inventaire annuel", new Cas(() -> cheptel.genererHerdComposition(id, 2026), GENERATE_HERD_COMPOSITION));
        cas.put("décision sur un inventaire", new Cas(() -> cheptel.validateOrRejectHerdComposition(null), VALIDATE_HERD_COMPOSITION));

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
