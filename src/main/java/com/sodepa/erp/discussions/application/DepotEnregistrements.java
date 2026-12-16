package com.sodepa.erp.discussions.application;

import java.io.InputStream;

/** Où le serveur vidéo dépose ses captures, le temps que l'ERP les traite. */
public interface DepotEnregistrements {

    long taille(String cle);

    InputStream ouvrir(String cle);

    /** Sans effet si le fichier n'y est plus. */
    void supprimer(String cle);
}
