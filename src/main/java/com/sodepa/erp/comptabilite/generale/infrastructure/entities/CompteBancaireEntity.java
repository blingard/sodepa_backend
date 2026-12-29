package com.sodepa.erp.comptabilite.generale.infrastructure.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Compte bancaire détenu par la SODEPA auprès d'une banque partenaire (M36).
 *
 * <p>Permet de gérer plusieurs comptes bancaires par établissement partenaire
 * (Siège, abattoirs, ranches) avec RIB/IBAN, agence domiciliataire, titulaire,
 * signataires habilités, rattachement organisationnel et suivi des chéquiers.</p>
 */
@Entity
@Table(name = "comptes_bancaires")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CompteBancaireEntity {

    @Id
    @Column(updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "banque_id", nullable = false)
    private BanqueEntity banque;

    @Column(name = "numero_compte", nullable = false, unique = true, length = 64)
    private String numeroCompte;

    @Column(name = "rib_complet", length = 120)
    private String ribComplet;

    @Column(name = "iban", length = 64)
    private String iban;

    @Column(name = "agence", nullable = false, length = 160)
    private String agence;

    @Column(name = "titulaire", nullable = false, length = 200)
    private String titulaire;

    @Column(name = "signataires", length = 500)
    private String signataires;

    @Column(name = "unite_organisationnelle_code", length = 40)
    private String uniteOrganisationnelleCode;

    @Column(name = "compte_comptable_code", nullable = false, length = 20)
    private String compteComptableCode;

    @Column(name = "devise", nullable = false, length = 10)
    @Builder.Default
    private String devise = "XAF";

    @Column(name = "chequiers_info", length = 300)
    private String chequiersInfo;

    @Column(name = "actif", nullable = false)
    @Builder.Default
    private boolean actif = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.devise == null || this.devise.isBlank()) {
            this.devise = "XAF";
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
