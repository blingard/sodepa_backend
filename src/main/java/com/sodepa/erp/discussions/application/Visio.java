package com.sodepa.erp.discussions.application;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Le serveur vidéo. L'ERP ouvre et ferme les salles et décide qui y entre ; le
 * serveur transporte le son et l'image, et annonce les arrivées et les départs.
 */
public interface Visio {

    /** @throws com.sodepa.erp.share.erreurs.ServiceIndisponibleException si le serveur ne répond pas ou n'est pas configuré */
    void ouvrirSalle(UUID salle);

    /** Celles de ces salles qui sont ouvertes. Mêmes échecs que {@link #ouvrirSalle}. */
    Set<UUID> ouvertes(Collection<UUID> salles);

    /** Fait sortir tout le monde. Sans effet si la salle est déjà fermée ou le serveur injoignable. */
    void fermerSalle(UUID salle);

    /** Fait sortir cette personne. Sans effet si elle n'y est pas ou si le serveur est injoignable. */
    void faireSortir(UUID salle, UUID compte);

    /** Qui est dans cette salle. Mêmes échecs que {@link #ouvrirSalle}. */
    Set<UUID> presents(UUID salle);

    /**
     * De quoi entrer dans cette salle, sous ce nom, dans les minutes qui viennent.
     *
     * @param externe personne sans compte : les autres le voient à côté de son nom
     */
    String jeton(UUID salle, UUID compte, String nom, boolean externe);

    /** Adresse à laquelle le navigateur se connecte. */
    String adresse();

    /** {@code MICRO} : quelqu'un publie un micro. {@code CAPTURE} : un enregistrement est fini, réussi ou non. */
    enum TypeAnnonce {ARRIVEE, DEPART, SALLE_FERMEE, MICRO, CAPTURE}

    /** @param compte qui arrive ou part ; vide pour le reste */
    record Annonce(TypeAnnonce type, UUID salle, UUID compte) {
    }

    /**
     * Lit une annonce du serveur vidéo ; vide si elle ne nous concerne pas.
     *
     * @throws com.sodepa.erp.share.erreurs.AccesRefuseException si elle n'est pas signée par lui
     */
    Optional<Annonce> lire(byte[] corps, String signature);
}
