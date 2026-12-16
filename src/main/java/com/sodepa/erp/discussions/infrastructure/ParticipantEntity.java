package com.sodepa.erp.discussions.infrastructure;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Un participant, et ce qu'il a lu. Dans un canal d'unité, la ligne ne donne
 * aucun accès : elle retient seulement la lecture.
 */
@Entity
@Table(name = "discussions_participants",
        uniqueConstraints = @UniqueConstraint(name = "uk_discussions_participants",
                columnNames = {"discussion_id", "utilisateur_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ParticipantEntity {

    /** Réponse à l'invitation à une réunion. */
    public enum Reponse {
        ACCEPTEE, REFUSEE
    }

    @Id
    private UUID id;

    @Column(name = "discussion_id", nullable = false)
    private UUID discussionId;

    @Column(name = "utilisateur_id", nullable = false)
    private UUID utilisateurId;

    /** Dans un groupe : peut le renommer, y ajouter et en retirer des personnes. */
    @Column(nullable = false)
    private boolean gestionnaire;

    /** Les messages jusqu'à ce numéro, d'avant son arrivée dans le groupe, ne lui sont pas montrés. */
    @Column(name = "visible_depuis", nullable = false)
    private long visibleDepuis;

    @Column(name = "lu_jusqua", nullable = false)
    private long luJusqua;

    @Column(name = "date_ajout", nullable = false)
    private Instant dateAjout;

    /** Dans une réunion : vide tant que l'invité n'a pas répondu. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Reponse reponse;
}
