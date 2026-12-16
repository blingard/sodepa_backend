package com.sodepa.erp.discussions.application;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ce que le serveur vidéo sait garder d'une salle. Les fichiers arrivent dans le
 * {@link DepotEnregistrements}, quand la capture est finie.
 */
public interface Enregistreur {

    /**
     * Filme la salle entière, image et son mêlés.
     *
     * @param cle où déposer la vidéo
     * @return l'identifiant de la capture
     * @throws com.sodepa.erp.share.erreurs.ServiceIndisponibleException si aucun enregistreur n'est libre
     */
    String filmer(UUID salle, String cle);

    /** Garde à part le son de ce micro. Mêmes échecs que {@link #filmer}. */
    String garderLeSon(UUID salle, String piste, String cle);

    /** Finit cette capture. Sans effet si elle l'est déjà ou si le serveur est injoignable. */
    void arreter(String capture);

    /** Les micros publiés dans la salle, coupés ou non. Mêmes échecs que {@link #filmer}. */
    List<Micro> micros(UUID salle);

    /** Les captures de cette salle, finies ou non, par identifiant. Mêmes échecs que {@link #filmer}. */
    Map<String, Capture> captures(UUID salle);

    record Micro(String piste, String nom) {
    }

    enum Avancement {EN_COURS, FINIE, RATEE}

    /** @param debut première image ou premier son gardé ; vide tant qu'elle n'a pas commencé */
    record Capture(Avancement avancement, Instant debut, Duration duree) {
    }
}
