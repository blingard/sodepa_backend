package com.sodepa.erp.ged.core.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Verrou exclusif Check-Out / Check-In garantissant un seul rédacteur actif par document dans Collabora.
 */
@Entity
@Table(name = "ged_verrou")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedVerrouEntity {

    @Id
    @Column(name = "document_id", nullable = false)
    private UUID documentId;

    @Column(name = "lock_token", nullable = false, unique = true, length = 120)
    private String lockToken;

    @Column(name = "detenteur_id", nullable = false, length = 64)
    private String detenteurId;

    @Column(name = "detenteur_nom", nullable = false, length = 150)
    private String detenteurNom;

    @Column(name = "acquis_le", nullable = false)
    private Instant acquisLe;

    @Column(name = "expire_le", nullable = false)
    private Instant expireLe;
}
