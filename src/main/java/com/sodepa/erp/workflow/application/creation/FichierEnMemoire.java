package com.sodepa.erp.workflow.application.creation;

import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

/** Fichier relu depuis la zone d'attente, remis au module comme s'il venait d'être déposé. */
final class FichierEnMemoire implements MultipartFile {

    private final String champ;
    private final String nom;
    private final String type;
    private final byte[] contenu;

    FichierEnMemoire(String champ, String nom, String type, byte[] contenu) {
        this.champ = champ;
        this.nom = nom;
        this.type = type;
        this.contenu = contenu != null ? contenu : new byte[0];
    }

    @Override
    public String getName() {
        return champ;
    }

    @Override
    public String getOriginalFilename() {
        return nom;
    }

    @Override
    public String getContentType() {
        return type;
    }

    @Override
    public boolean isEmpty() {
        return contenu.length == 0;
    }

    @Override
    public long getSize() {
        return contenu.length;
    }

    @Override
    public byte[] getBytes() {
        return contenu.clone();
    }

    @Override
    public InputStream getInputStream() {
        return new ByteArrayInputStream(contenu);
    }

    @Override
    public void transferTo(File dest) throws IOException {
        Files.write(dest.toPath(), contenu);
    }
}
