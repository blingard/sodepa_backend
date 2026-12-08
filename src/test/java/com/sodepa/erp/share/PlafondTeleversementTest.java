package com.sodepa.erp.share;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le contrôle de contenu des fichiers suit {@code MULTIPART_MAX_FILE_SIZE}
 * (#223, point 8) : son plafond n'est plus fixé en dur à 20 Mo.
 */
class PlafondTeleversementTest {

    private static final byte[] PDF = "%PDF-1.7\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    @AfterEach
    void retablir() {
        FileUploadSecurityValidator.definirPlafond(FileUploadSecurityValidator.PLAFOND_PAR_DEFAUT);
    }

    @Test
    @DisplayName("sans configuration, le plafond reste 20 Mo")
    void plafondParDefaut() {
        assertEquals(20L * 1024 * 1024, FileUploadSecurityValidator.plafondOctets());
    }

    @Test
    @DisplayName("la configuration fixe le plafond : 50MB relève le contrôle à 50 Mo")
    void plafondRelevePourSuivreSpring() {
        new PlafondTeleversement(DataSize.parse("50MB"));

        assertEquals(50L * 1024 * 1024, FileUploadSecurityValidator.plafondOctets());
    }

    @Test
    @DisplayName("un fichier au-delà du plafond configuré est refusé, avec le plafond dans le message")
    void fichierAuDelaDuPlafondRefuse() {
        new PlafondTeleversement(DataSize.ofBytes(10));

        IllegalArgumentException refus = assertThrows(IllegalArgumentException.class, () ->
                FileUploadSecurityValidator.validateAndDetectContentType(
                        new MockMultipartFile("f", "acte.pdf", "application/pdf", PDF), "pdf"));
        assertTrue(refus.getMessage().contains("10 octets"), refus.getMessage());
    }

    @Test
    @DisplayName("un plafond nul ou négatif est refusé au démarrage")
    void plafondInvalideRefuse() {
        assertThrows(IllegalArgumentException.class, () -> new PlafondTeleversement(DataSize.ofBytes(0)));
    }
}
