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
 * Une personne sans compte, invitée à une réunion. Son lien lui permet de
 * demander à entrer ; l'organisateur décide.
 */
@Entity
// L'invité donne signe de vie pendant que l'organisateur décide : aucun des deux ne doit défaire l'autre.
@DynamicUpdate
@Table(name = "discussions_invites_externes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InviteExterneEntity {

    /** Aussi son identité dans la salle d'appel. */
    @Id
    private UUID id;

    @Column(name = "reunion_id", nullable = false)
    private UUID reunionId;

    @Column(nullable = false, length = 100)
    private String nom;

    @Column(nullable = false, length = 180)
    private String email;

    /** Le secret du lien. Gardé tel quel : chaque e-mail, jusqu'au rappel, redonne le même lien. */
    @Column(nullable = false, length = 64)
    private String jeton;

    @Column(name = "demande_le")
    private Instant demandeLe;

    /** Dernier signe de sa page, tant qu'il attend : sans lui, il est reparti. */
    @Column(name = "vu_le")
    private Instant vuLe;

    @Column(name = "admis_le")
    private Instant admisLe;

    @Column(name = "refuse_le")
    private Instant refuseLe;
}
