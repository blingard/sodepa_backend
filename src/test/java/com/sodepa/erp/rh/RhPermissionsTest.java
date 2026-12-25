package com.sodepa.erp.rh;

import com.sodepa.erp.rh.application.RhService;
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
 * Personnel (lot 3) : les lectures s'ouvraient à quiconque détenait l'une des
 * six permissions d'employé, et à toute session pour son propre dossier, la
 * grille salariale et les dérogations. Chaque méthode exige désormais la
 * permission de sa route ; son propre dossier se lit par {@code /mon-dossier}.
 * <p>
 * Les dépôts sont laissés à {@code null} : un refus obtenu prouve que le
 * contrôle passe avant tout accès aux données.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class RhPermissionsTest {

    @Mock
    private UtilsService utilsService;

    @InjectMocks
    private RhService rh;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        UUID id = UUID.randomUUID();
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("grille salariale", new Cas(() -> rh.getGrilleSalariale(), VIEW_EMPLOYE));
        cas.put("employés", new Cas(() -> rh.listerEmployes(null, null, null), LIST_EMPLOYE));
        cas.put("employés à affecter", new Cas(() -> rh.employesAAffecter(), CREATE_AFFECTATION));
        cas.put("employés à reclasser", new Cas(() -> rh.employesAReclasser(), MANAGE_FORMATION));
        cas.put("employés à reclasser, avec recherche", new Cas(() -> rh.employesAReclasser("bello", 10), MANAGE_FORMATION));
        cas.put("employé", new Cas(() -> rh.getEmployeById(id), VIEW_EMPLOYE));
        cas.put("employé par matricule", new Cas(() -> rh.getEmployeByMatricule("MAT-0001"), VIEW_EMPLOYE));
        cas.put("recrutement", new Cas(() -> rh.creerEmploye(null), CREATE_EMPLOYE));
        cas.put("modification", new Cas(() -> rh.modifierEmploye(id, null), UPDATE_EMPLOYE));
        cas.put("suppression", new Cas(() -> rh.supprimerEmploye(id), DELETE_EMPLOYE));
        cas.put("décision sur un employé", new Cas(() -> rh.validateOrRejectEmploye(null), VALIDATE_EMPLOYE));
        cas.put("dérogation", new Cas(() -> rh.accorderDerogation(null), CREATE_DEROGATION));
        cas.put("révocation", new Cas(() -> rh.revoquerDerogation(id), UPDATE_DEROGATION));
        cas.put("décision sur une dérogation", new Cas(() -> rh.validateOrRejectDerogation(null), VALIDATE_DEROGATION));
        cas.put("dérogations", new Cas(() -> rh.listerDerogations(null), VIEW_DEROGATION));
        cas.put("contrats", new Cas(() -> rh.listerContrats(null, null), LIST_EMPLOYE));
        cas.put("contrat", new Cas(() -> rh.getContratById(id), VIEW_EMPLOYE));
        cas.put("approbation DG d'un contrat", new Cas(() -> rh.approuverContratDg(id, null), VALIDATE_EMPLOYE));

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
