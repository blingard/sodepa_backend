package com.sodepa.erp.discussions.application;

import java.io.InputStream;
import java.util.List;

/** Met la parole en texte, sur un serveur de la SODEPA. */
public interface Transcripteur {

    /** Un service est installé ; sans lui, les réunions s'enregistrent sans retranscription. */
    boolean installe();

    /**
     * Reconnaît ce qui se dit dans ce son. Peut durer plus longtemps que le son lui-même.
     *
     * @throws com.sodepa.erp.share.erreurs.ServiceIndisponibleException si le service ne répond pas
     */
    List<Phrase> transcrire(InputStream son);

    /** @param debut en millisecondes depuis le début du son */
    record Phrase(long debut, long fin, String texte) {
    }
}
