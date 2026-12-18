package com.sodepa.erp.formation;

import com.sodepa.erp.formation.application.FormationService;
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
 * Formation (lot 3) : les lectures et le travail du Service de la formation
 * s'ouvraient avec les permissions de la fiche d'employé, et le contrôle
 * sautait hors session. Chaque méthode du service exige désormais la permission
 * de sa route.
 * <p>
 * Les dépôts sont laissés à {@code null} : un refus obtenu prouve que le
 * contrôle passe avant tout accès aux données.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class FormationPermissionsTest {

    @Mock
    private UtilsService utilsService;

    @InjectMocks
    private FormationService formation;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        UUID id = UUID.randomUUID();
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("plans", new Cas(() -> formation.listerPlans(), VIEW_FORMATION));
        cas.put("plan", new Cas(() -> formation.obtenirPlan(id), VIEW_FORMATION));
        cas.put("stages", new Cas(() -> formation.listerStages(null, null), VIEW_FORMATION));
        cas.put("reclassements", new Cas(() -> formation.listerReclassements(), VIEW_FORMATION));
        cas.put("inscriptions", new Cas(() -> formation.listerInscriptions(id, null), VIEW_FORMATION));
        cas.put("création d'un plan", new Cas(() -> formation.creerPlan(null), MANAGE_FORMATION));
        cas.put("action de formation", new Cas(() -> formation.ajouterAction(null), MANAGE_FORMATION));
        cas.put("inscription", new Cas(() -> formation.inscrireEmploye(null), MANAGE_FORMATION));
        cas.put("stagiaire", new Cas(() -> formation.enregistrerStagiaire(null), MANAGE_FORMATION));
        cas.put("demande de rallonge", new Cas(() -> formation.demanderRallongeStage(null), MANAGE_FORMATION));
        cas.put("clôture de stage", new Cas(() -> formation.cloturerStage(id), MANAGE_FORMATION));
        cas.put("proposition de reclassement", new Cas(() -> formation.proposerReclassement(null), MANAGE_FORMATION));
        cas.put("visa SDRH", new Cas(() -> formation.viserSdrh(id), VISER_PLAN_FORMATION_SDRH));
        cas.put("visa DAF", new Cas(() -> formation.viserDaf(id), VISER_PLAN_FORMATION_DAF));
        cas.put("approbation DG", new Cas(() -> formation.approuverDg(id), APPROUVER_PLAN_FORMATION_DG));
        cas.put("décision sur la rallonge",
                new Cas(() -> formation.validerRallonge(id, true, LocalDate.of(2027, 1, 31)), ACCORDER_RALLONGE_STAGE_DG));
        cas.put("validation du reclassement", new Cas(() -> formation.validerReclassementDg(id), VALIDER_RECLASSEMENT_DG));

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
