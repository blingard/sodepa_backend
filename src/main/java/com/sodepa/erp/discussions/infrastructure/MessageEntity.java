package com.sodepa.erp.discussions.infrastructure;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Un message. Supprimé, il garde sa place, son auteur et ses dates, mais plus son texte. */
@Entity
@Table(name = "discussions_messages",
        uniqueConstraints = @UniqueConstraint(name = "uk_discussions_messages_numero",
                columnNames = {"discussion_id", "numero"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MessageEntity {

    @Id
    private UUID id;

    @Column(name = "discussion_id", nullable = false)
    private UUID discussionId;

    /** Rang dans la discussion, à partir de 1. */
    @Column(nullable = false)
    private long numero;

    @Column(name = "auteur_id", nullable = false)
    private UUID auteurId;

    @Column(columnDefinition = "text")
    private String texte;

    @Column(name = "date_envoi", nullable = false)
    private Instant dateEnvoi;

    @Column(name = "modifie_le")
    private Instant modifieLe;

    @Column(name = "supprime_le")
    private Instant supprimeLe;

    /** L'appel dont ce message garde la trace ; il n'a alors ni texte ni fichier. */
    @Column(name = "appel_id")
    private UUID appelId;
}
