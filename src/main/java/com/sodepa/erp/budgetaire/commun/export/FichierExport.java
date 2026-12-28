package com.sodepa.erp.budgetaire.commun.export;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** Fichier produit, prêt à être rendu en pièce jointe. */
public record FichierExport(String nomFichier, String typeMime, byte[] contenu) {

    /** Réponse HTTP qui télécharge le fichier sous son nom. */
    public ResponseEntity<byte[]> enReponse() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(typeMime))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(nomFichier, StandardCharsets.UTF_8).build().toString())
                .body(contenu);
    }
}
