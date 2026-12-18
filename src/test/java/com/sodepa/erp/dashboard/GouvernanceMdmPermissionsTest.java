package com.sodepa.erp.dashboard;

import com.sodepa.erp.dashboard.application.GouvernanceMdmService;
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

import java.time.LocalDate;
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
 * Gouvernance des référentiels (lot 3) : les lectures ne contrôlaient rien et
 * les écritures s'ouvraient avec des permissions d'autres domaines
 * (organigramme, plan comptable, tiers, utilisateurs, workflow). Chaque méthode
 * du service exige désormais celle de sa route.
 * <p>
 * Les dépôts sont laissés à {@code null} : un refus obtenu prouve que le
 * contrôle passe avant tout accès aux données.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class GouvernanceMdmPermissionsTest {

    @Mock
    private UtilsService utilsService;

    @InjectMocks
    private GouvernanceMdmService mdm;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        UUID id = UUID.randomUUID();
        LocalDate date = LocalDate.of(2026, 12, 5);
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("familles", new Cas(() -> mdm.listerFamilles(null), VIEW_REFERENTIEL_MDM));
        cas.put("sous-domaines", new Cas(() -> mdm.listerSousDomaines(), VIEW_REFERENTIEL_MDM));
        cas.put("fiches", new Cas(() -> mdm.rechercherFiches("SITE", null, null, null), VIEW_REFERENTIEL_MDM));
        cas.put("fiche à date", new Cas(() -> mdm.consulterFicheADate("SITE", "S1", date), VIEW_REFERENTIEL_MDM));
        cas.put("doublons potentiels", new Cas(() -> mdm.detecterDoublonsPotentiels("SITE", "Ranch"), VIEW_REFERENTIEL_MDM));
        cas.put("export CSV", new Cas(() -> mdm.exporterFichesCsv("SITE", null, null), VIEW_REFERENTIEL_MDM));
        cas.put("évolutions d'organigramme", new Cas(() -> mdm.listerEvolutionsStructure(null), GET_ORGANIGRAMME_INFO));
        cas.put("modèles de documents", new Cas(() -> mdm.listerModelesDocuments(), VIEW_REFERENTIEL_MDM));
        cas.put("pack hors ligne", new Cas(() -> mdm.exporterPackModeDegradeUnite("NDOKAYO"), VIEW_REFERENTIEL_MDM));
        cas.put("tableau de bord", new Cas(() -> mdm.calculerTableauDeBordGouvernance(null), VIEW_REFERENTIEL_MDM));
        cas.put("code suivant", new Cas(() -> mdm.genererProchainCodeFiche("SITE"), INIT_FICHE_MDM));
        cas.put("soumission", new Cas(() -> mdm.soumettreOuVersionnerFiche(null), INIT_FICHE_MDM));
        cas.put("import en masse", new Cas(() -> mdm.importerFichesEnMasse(new com.sodepa.erp.dashboard.application.ImportFichesMdm("SITE", List.of(), null, null)), INIT_FICHE_MDM));
        cas.put("suppression d'un brouillon", new Cas(() -> mdm.suppriméerFicheBrouillon(id), INIT_FICHE_MDM));
        cas.put("décision", new Cas(() -> mdm.validerOuRejeterFicheMetier(id, null, null, true, null), VALIDATE_FICHE_MDM));
        cas.put("suspension", new Cas(() -> mdm.suspendreOuArchiverFiche("SITE", "S1", null, "motif"), VALIDATE_FICHE_MDM));
        cas.put("fusion de doublons", new Cas(() -> mdm.fusionnerFichesDoublons("SITE", "S1", "S2", null), VALIDATE_FICHE_MDM));
        cas.put("évolution d'organigramme", new Cas(() -> mdm.enregistréerFicheOuEvolutionUnite(null), VALIDATE_FICHE_MDM));
        cas.put("famille", new Cas(() -> mdm.creerFamille(null), MANAGE_REFERENTIEL_MDM));
        cas.put("modèle de document", new Cas(() -> mdm.creerModeleDocument(null), MANAGE_REFERENTIEL_MDM));
        cas.put("réversibilité", new Cas(() -> mdm.exporterReversibiliteIntegrale(), MANAGE_REFERENTIEL_MDM));
        cas.put("numéro de document", new Cas(() -> mdm.genererNumeroDocumentOfficiel("NOTE", "DG", 2026), NUMEROTER_DOCUMENT_MDM));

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
