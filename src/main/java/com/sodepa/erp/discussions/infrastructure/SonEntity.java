package com.sodepa.erp.discussions.infrastructure;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Le son d'une personne pendant un enregistrement. Qui sort et revient en a
 * plusieurs. Le fichier disparaît une fois la retranscription faite.
 */
@Entity
@Table(name = "discussions_enregistrements_sons")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SonEntity {

    /** {@code PERDU} : le serveur vidéo n'a pas pu le garder ; la retranscription s'en passe. */
    public enum Etat {EN_COURS, PRET, PERDU}

    @Id
    private UUID id;

    @Column(name = "enregistrement_id", nullable = false)
    private UUID enregistrementId;

    /** Le micro, tel que le serveur vidéo le nomme. */
    @Column(nullable = false, length = 64)
    private String piste;

    @Column(nullable = false, length = 64)
    private String capture;

    /** Qui parle, tel que la réunion le voyait. */
    @Column(nullable = false, length = 200)
    private String nom;

    private Instant debut;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Etat etat;

    /** Ce qui a été reconnu, en JSON, le temps que tous les sons soient faits. */
    @Column(columnDefinition = "text")
    private String phrases;

    public String cle() {
        return enregistrementId + "/" + id + ".ogg";
    }
}
