package com.sodepa.erp.discussions.infrastructure;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Un appel dans une discussion ; son identifiant est aussi le nom de la salle du serveur vidéo. */
@Entity
@Table(name = "discussions_appels")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppelEntity {

    @Id
    private UUID id;

    @Column(name = "discussion_id", nullable = false)
    private UUID discussionId;

    @Column(name = "lance_par", nullable = false)
    private UUID lancePar;

    /** Appel vidéo ; sinon, les caméras sont éteintes à l'entrée. */
    @Column(nullable = false)
    private boolean video;

    @Column(nullable = false)
    private Instant debut;

    /** Arrivée d'une deuxième personne ; vide pour un appel resté sans réponse. */
    @Column(name = "repondu_le")
    private Instant reponduLe;

    /** Vide tant que l'appel est en cours. */
    private Instant fin;
}
