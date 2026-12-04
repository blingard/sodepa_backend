package com.sodepa.erp.ged;

import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * GED (lot 3) : ses routes s'ouvraient avec huit permissions empruntées aux
 * marchés, à la comptabilité, à la RH et au workflow. Chaque action exige
 * désormais sa permission propre, contrôlée dans le service.
 */
@ExtendWith(MockitoExtension.class)
class GedPermissionsTest {

    private static final UUID DOCUMENT = UUID.randomUUID();

    @Mock private DocumentGedRepository documentGedRepository;
    @Mock private MinioService minioService;
    @Mock private UtilsService utilsService;

    private GedService service;

    @BeforeEach
    void preparer() {
        service = new GedService(documentGedRepository, minioService);
        ReflectionTestUtils.setField(service, "utilsService", utilsService);
    }

    @Test
    @DisplayName("chaque action est refusée sans sa permission, avant tout accès aux documents")
    void chaqueActionExigeSaPermission() {
        Map<Permissions, List<Executable>> actions = Map.of(
                Permissions.ARCHIVE_DOCUMENT_GED, List.of(
                        () -> service.archiverDocument(null, "MARCHE", UUID.randomUUID(), null, null, null, null, null),
                        () -> service.archiverDocumentJson(new DocumentGedEntity())),
                Permissions.VIEW_DOCUMENT_GED, List.of(
                        () -> service.consulterDocumentsEntite("MARCHE", UUID.randomUUID()),
                        () -> service.rechercherDocuments("MARCHE", null, "contrat"),
                        () -> service.verifierIntegriteEtSignature(DOCUMENT, null)),
                Permissions.SIGN_DOCUMENT_GED, List.of(
                        () -> service.signerDocumentElectroniquement(DOCUMENT, "Désiré Wetjeng")),
                Permissions.DELETE_DOCUMENT_GED, List.of(
                        () -> service.supprimerDocument(DOCUMENT)));

        actions.forEach((permission, appels) -> {
            reset(utilsService);
            doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(permission);
            for (Executable appel : appels) {
                assertThrows(AccesRefuseException.class, appel, permission.name());
            }
            verify(utilsService, times(appels.size())).hasPermission(permission);
        });
        verifyNoInteractions(documentGedRepository, minioService);
    }

    @Test
    @DisplayName("avec VIEW_DOCUMENT_GED, la consultation lit les documents de l'entité")
    void consultationAcceptee() {
        UUID marche = UUID.randomUUID();
        when(documentGedRepository.findByTypeEntiteAndEntiteIdOrderByDateUploadDesc("MARCHE", marche)).thenReturn(List.of());

        assertTrue(service.consulterDocumentsEntite("MARCHE", marche).isEmpty());
        verify(utilsService).hasPermission(Permissions.VIEW_DOCUMENT_GED);
    }
}
