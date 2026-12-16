package com.sodepa.erp.discussions.presentation;

import com.sodepa.erp.discussions.application.VuesDiscussions.Contenu;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** Un fichier reçu d'un collègue se télécharge toujours, et ne s'ouvre jamais comme une page de l'ERP. */
final class TelechargementFichier {

    private TelechargementFichier() {
    }

    static ResponseEntity<Resource> de(Contenu fichier) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(fichier.taille())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(fichier.nom(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox; default-src 'none'")
                .body(new InputStreamResource(fichier.flux()));
    }
}
