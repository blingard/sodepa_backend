package com.sodepa.erp.ged;

import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Fichier refusé par le contrôle de contenu de la GED (#223, point 5) : c'est
 * une erreur de l'utilisateur (400 {@code FICHIER_NON_CONFORME}), plus une
 * erreur interne. Une pièce métier dont le module a déjà vérifié la nature est
 * archivée sous l'extension qu'il impose, quel que soit le nom envoyé.
 */
@ExtendWith(MockitoExtension.class)
class GedFichierNonConformeTest {

    private static final byte[] PDF = "%PDF-1.7\n1 0 obj << >> endobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);
    private static final UUID EXERCICE = UUID.randomUUID();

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
    @DisplayName("un PDF envoyé sous le nom scan.jpg : 400 FICHIER_NON_CONFORME, rien n'est archivé")
    void contenuContraireAuNomRefuseEn400() {
        MockMultipartFile scan = new MockMultipartFile("document", "scan.jpg", "image/jpeg", PDF);

        RequeteInvalideException refus = assertThrows(RequeteInvalideException.class, () -> service.archiverDocument(
                scan, "MARCHE", UUID.randomUUID(), null, null, null, null, null));

        assertEquals("FICHIER_NON_CONFORME", refus.getCode());
        assertTrue(refus.getMessage().contains("scan.jpg"), refus.getMessage());
        verify(documentGedRepository, never()).save(any());
        verify(minioService, never()).uploadFile(any(), anyString());
    }

    @Test
    @DisplayName("pièce métier : archivée sous l'extension imposée par le module, scan.jpg devient scan.pdf")
    void pieceMetierArchiveeSousExtensionImposee() throws Exception {
        MockMultipartFile scan = new MockMultipartFile("document", "scan.jpg", "image/jpeg", PDF);
        when(documentGedRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        DocumentGedEntity document = service.archiverPieceMetier(scan, "pdf", "BUDGET_EXERCICE", EXERCICE,
                "RESOLUTION_CA", "Résolution", "budget", 10);

        assertEquals("scan.pdf", document.getNomFichier());
        assertEquals("application/pdf", document.getContentType());
        assertTrue(document.getS3Cle().endsWith("_scan.pdf"), document.getS3Cle());
        verify(minioService).uploadFile(eq(scan), eq(document.getS3Cle()));
    }

    @Test
    @DisplayName("pièce métier qui n'est pas un PDF malgré l'extension imposée : 400 FICHIER_NON_CONFORME")
    void pieceMetierNonConformeRefusee() {
        MockMultipartFile texte = new MockMultipartFile("document", "resolution.pdf", "application/pdf",
                "pas un pdf".getBytes(StandardCharsets.US_ASCII));

        RequeteInvalideException refus = assertThrows(RequeteInvalideException.class, () -> service.archiverPieceMetier(
                texte, "pdf", "BUDGET_EXERCICE", EXERCICE, "RESOLUTION_CA", "Résolution", "budget", 10));

        assertEquals("FICHIER_NON_CONFORME", refus.getCode());
        verify(documentGedRepository, never()).save(any());
    }

    @Test
    @DisplayName("stockage arrêté : 503 STOCKAGE_INDISPONIBLE, aucune fiche sans contenu (#286)")
    void stockageArreteRefuseLArchivage() {
        MockMultipartFile decision = new MockMultipartFile("document", "decision.pdf", "application/pdf", PDF);
        when(minioService.uploadFile(any(), anyString())).thenThrow(new RuntimeException("Connection refused: minio:9000"));

        ServiceIndisponibleException refus = assertThrows(ServiceIndisponibleException.class, () -> service.archiverPieceMetier(
                decision, "pdf", "BUDGET_EXERCICE", EXERCICE, "DECISION_EXECUTOIRE", "Décision", "budget", 10));

        assertEquals("STOCKAGE_INDISPONIBLE", refus.getCode());
        assertTrue(refus.getMessage().contains("decision.pdf"), refus.getMessage());
        assertFalse(refus.getMessage().contains("minio"), refus.getMessage());
        verify(documentGedRepository, never()).save(any());
    }
}
