package com.sodepa.erp.organigramme;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.organigramme.application.ports.OrganigrammePort;
import com.sodepa.erp.organigramme.application.usecase.GetArborescenceCompleteUseCase;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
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
import java.util.UUID;

import static com.sodepa.erp.utils.Permissions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Organigramme (lot 3) : les lectures étaient ouvertes à toute session, et
 * versions et types de structures ne se contrôlaient que sur la route, en
 * « ou ». Chaque méthode de l'adaptateur exige désormais la permission de sa
 * route ; les écritures d'unité, de poste, d'affectation, de délégation et
 * d'objectif étaient déjà contrôlées (voir {@link ObjectifsUnitePermissionTest}).
 * <p>
 * Les dépôts sont laissés à {@code null} : un refus obtenu prouve que le
 * contrôle passe avant tout accès aux données.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class OrganigrammePermissionsTest {

    @Mock
    private UtilsService utilsService;

    @Mock
    private OrganigrammePort organigrammePort;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode de l'adaptateur refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        OrganigrammeAdapter adapter = new OrganigrammeAdapter(null, null, null, null, null, null, null, null, null,
                null, utilsService, new ObjectMapper(), null, null, null, null, null, null, null);
        UUID id = UUID.randomUUID();
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("unités", new Cas(adapter::listerUnites, GET_ORGANIGRAMME_INFO));
        cas.put("sous-arbre", new Cas(() -> adapter.getSousArbreUnite(id), GET_ORGANIGRAMME_INFO));
        cas.put("postes", new Cas(() -> adapter.listerPostes(null), GET_ORGANIGRAMME_INFO));
        cas.put("chaîne hiérarchique", new Cas(() -> adapter.getChaineHierarchiqueDetaillee(id, 10), GET_ORGANIGRAMME_INFO));
        cas.put("délégations", new Cas(adapter::listerDelegationsActives, GET_ORGANIGRAMME_INFO));
        cas.put("versions", new Cas(adapter::listerVersions, GET_ORGANIGRAMME_INFO));
        cas.put("types de structures", new Cas(adapter::listerTypesStructures, GET_ORGANIGRAMME_INFO));
        cas.put("type de structure", new Cas(() -> adapter.getTypeStructure(id), GET_ORGANIGRAMME_INFO));
        cas.put("objectifs", new Cas(() -> adapter.listerObjectifsUnite(id, 2026), GET_ORGANIGRAMME_INFO));
        cas.put("projet de version", new Cas(() -> adapter.creerVersion(null), INIT_CREATE_ORGANIGRAMME));
        cas.put("mise en vigueur", new Cas(() -> adapter.activerVersion(id), VALIDATE_OR_REJECT_ORGANIGRAMME));
        cas.put("nouveau type", new Cas(() -> adapter.creerTypeStructure(null), INIT_CREATE_ORGANIGRAMME));
        cas.put("modification d'un type", new Cas(() -> adapter.modifierTypeStructure(null), INIT_UPDATE_ORGANIGRAMME));
        cas.put("désactivation d'un type", new Cas(() -> adapter.supprimerTypeStructure(id), INIT_UPDATE_ORGANIGRAMME));
        cas.put("unité", new Cas(() -> adapter.creerUnite(null), CREATE_UNITE));
        cas.put("déplacement", new Cas(() -> adapter.deplacerUnite(null), UPDATE_UNITE));
        cas.put("décision sur une unité", new Cas(() -> adapter.validateOrRejectUnite(null), VALIDATE_UNITE));
        cas.put("poste", new Cas(() -> adapter.creerPoste(null), CREATE_POSTE));
        cas.put("décision sur un poste", new Cas(() -> adapter.validateOrRejectPoste(null), VALIDATE_POSTE));
        cas.put("affectation", new Cas(() -> adapter.affecterCollaborateur(null), CREATE_AFFECTATION));
        cas.put("clôture d'affectation", new Cas(() -> adapter.cloturerAffectation(null), UPDATE_AFFECTATION));
        cas.put("décision sur une affectation", new Cas(() -> adapter.validateOrRejectAffectation(null), VALIDATE_AFFECTATION));
        cas.put("délégation", new Cas(() -> adapter.creerDelegation(null), CREATE_DELEGATION));
        cas.put("décision sur une délégation", new Cas(() -> adapter.validateOrRejectDelegation(null), VALIDATE_DELEGATION));
        cas.put("vérification d'une unité", new Cas(() -> adapter.verifierCreationUnite(null), CREATE_UNITE));
        cas.put("vérification d'un poste", new Cas(() -> adapter.verifierCreationPoste(null), CREATE_POSTE));
        cas.put("vérification d'une affectation", new Cas(() -> adapter.verifierCreationAffectation(null), CREATE_AFFECTATION));
        cas.put("vérification d'une délégation", new Cas(() -> adapter.verifierCreationDelegation(null), CREATE_DELEGATION));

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

    @Test
    @DisplayName("l'arborescence, mise en cache par l'adaptateur, se contrôle dans son cas d'utilisation")
    void arborescenceControleeAvantLeCache() {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(GET_ORGANIGRAMME_INFO);
        GetArborescenceCompleteUseCase useCase = new GetArborescenceCompleteUseCase(organigrammePort, utilsService);

        assertThrows(AccesRefuseException.class, useCase::execute);
        verifyNoInteractions(organigrammePort);
    }

    private record Cas(Executable appel, Permissions permission) {
    }
}
