package com.sodepa.erp.discussions.application;

import java.io.InputStream;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** La GED, pour ce qu'une réunion laisse. Seuls l'organisateur et les invités de l'ERP l'ouvrent. */
public interface ArchivesReunions {

    /** À quoi se rattache ce qu'on range. Ranger deux fois la même chose rend le premier document. */
    record Dossier(UUID enregistrement, UUID reunion, String sujet, Instant debut, UUID organisateur,
                   Set<UUID> invites) {
    }

    /** @return le document de la GED */
    UUID rangerVideo(Dossier dossier, InputStream video, long taille);

    /** @return le document de la GED, que l'organisateur peut corriger */
    UUID rangerTexte(Dossier dossier, byte[] docx);

    /** Ouvre ce document à la personne connectée, selon les droits de la GED. Vide si la GED ne le garde plus. */
    Optional<Fichier> ouvrir(UUID document);

    /** Le même, sans contrôle : réservé à qui a déjà passé {@link #ouvrir}. */
    Optional<Fichier> relire(UUID document);

    record Fichier(String nom, String mime, long taille, Morceaux morceaux) {
    }

    interface Morceaux {
        InputStream lire(long debut, long longueur);
    }
}
