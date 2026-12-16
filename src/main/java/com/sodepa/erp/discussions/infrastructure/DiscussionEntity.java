package com.sodepa.erp.discussions.infrastructure;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Une discussion. Le canal d'une unité porte l'identifiant de cette unité. */
@Entity
@Table(name = "discussions",
        uniqueConstraints = @UniqueConstraint(name = "uk_discussions_cle_privee", columnNames = "cle_privee"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiscussionEntity {

    public enum Type {
        /** Entre deux personnes. */
        PRIVEE,
        /** Entre les personnes choisies par ses gestionnaires. */
        GROUPE,
        /** Entre les occupants des postes d'une unité. */
        UNITE,
        /** Entre l'organisateur d'une réunion planifiée et ses invités, voir {@link ReunionEntity}. */
        REUNION
    }

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Type type;

    /** Nom d'un groupe ou sujet d'une réunion ; vide pour les autres, dont le nom se lit ailleurs. */
    @Column(length = 100)
    private String nom;

    /** Les deux comptes d'une discussion privée, triés : il n'y en a qu'une par paire. */
    @Column(name = "cle_privee", length = 73)
    private String clePrivee;

    /** Numéro du dernier message : il se lit et s'avance sous verrou, les numéros suivent donc l'ordre d'arrivée. */
    @Column(name = "dernier_numero", nullable = false)
    private long dernierNumero;

    @Column(name = "dernier_message_le")
    private Instant dernierMessageLe;

    @Column(name = "cree_par")
    private UUID creePar;

    @Column(name = "date_creation", nullable = false)
    private Instant dateCreation;
}
