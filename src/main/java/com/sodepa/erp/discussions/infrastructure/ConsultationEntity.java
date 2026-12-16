package com.sodepa.erp.discussions.infrastructure;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Une discussion ouverte par une personne habilitée qui n'y participe pas : qui, quand, pourquoi. */
@Entity
@Table(name = "discussions_consultations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConsultationEntity {

    @Id
    private UUID id;

    @Column(name = "discussion_id", nullable = false)
    private UUID discussionId;

    @Column(name = "consulte_par", nullable = false)
    private UUID consultePar;

    @Column(nullable = false, length = 500)
    private String motif;

    @Column(name = "date_ouverture", nullable = false)
    private Instant dateOuverture;

    /** Au-delà, il faut rouvrir la discussion avec un nouveau motif. */
    @Column(name = "expire_le", nullable = false)
    private Instant expireLe;
}
