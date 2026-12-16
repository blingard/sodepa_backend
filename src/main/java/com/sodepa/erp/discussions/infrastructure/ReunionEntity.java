package com.sodepa.erp.discussions.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;
import java.util.UUID;

/**
 * L'horaire d'une réunion planifiée. Son sujet, ses participants, ses messages
 * et ses appels sont ceux de la discussion dont elle porte l'identifiant.
 */
@Entity
// Le rappel n'écrit que sa colonne : il ne doit pas défaire un changement d'horaire fait au même instant.
@DynamicUpdate
@Table(name = "discussions_reunions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReunionEntity {

    @Id
    @Column(name = "discussion_id")
    private UUID discussionId;

    @Column(name = "organisateur_id", nullable = false)
    private UUID organisateurId;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private Instant debut;

    @Column(nullable = false)
    private Instant fin;

    /** Avance à chaque changement annoncé : les agendas ne retiennent que la version la plus haute. */
    @Column(nullable = false)
    private int version;

    /** Rappel envoyé, ou inutile parce que l'annonce est partie juste avant le début. */
    @Column(name = "rappel_le")
    private Instant rappelLe;

    @Column(name = "annulee_le")
    private Instant annuleeLe;

    @Column(name = "motif_annulation", length = 500)
    private String motifAnnulation;
}
