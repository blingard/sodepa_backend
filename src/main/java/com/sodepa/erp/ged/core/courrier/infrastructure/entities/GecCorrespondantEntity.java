package com.sodepa.erp.ged.core.courrier.infrastructure.entities;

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
 * Tiers correspondant (administration, fournisseur, client, partenaire) du Service Courrier (GEC).
 */
@Entity
@Table(name = "gec_correspondant")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GecCorrespondantEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "type_correspondant", nullable = false, length = 40)
    private String typeCorrespondant;

    @Column(name = "raison_sociale", nullable = false, length = 200)
    private String raisonSociale;

    @Column(name = "contact_nom", length = 150)
    private String contactNom;

    @Column(name = "email", length = 180)
    private String email;

    @Column(name = "telephone", length = 40)
    private String telephone;

    @Column(name = "adresse", length = 400)
    private String adresse;

    @Column(name = "actif", nullable = false)
    @Builder.Default
    private boolean actif = true;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;
}
