package com.sodepa.erp.tresorerie.caisses.infrastructure.entities;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Fiche de caisse centrale ou d'unité opérationnelle SODEPA (M37).
 *
 * <p>Matérialise la séparation réglementaire Caisse A (recettes) / Caisse B (menues dépenses)
 * et Caisse Centrale, avec fonds de caisse, plafonds d'encaisse/dépense, compte OHADA 571x
 * et désignation des caissiers titulaires et suppléants.</p>
 */
@Entity
@Table(name = "tresorerie_caisses")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CaisseEntity {

    @Id
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 160)
    private String libelle;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_caisse", nullable = false, length = 32)
    private TypeCaisse typeCaisse;

    @Column(name = "unite_organisationnelle_code", nullable = false, length = 40)
    private String uniteOrganisationnelleCode;

    @Column(name = "unite_organisationnelle_nom", length = 160)
    private String uniteOrganisationnelleNom;

    @Column(name = "compte_comptable_code", nullable = false, length = 20)
    private String compteComptableCode;

    @Column(name = "devise", nullable = false, length = 10)
    @Builder.Default
    private String devise = "XAF";

    @Column(name = "fonds_de_caisse_fcfa", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal fondsDeCaisseFcfa = BigDecimal.ZERO;

    @Column(name = "plafond_encaisse_fcfa", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal plafondEncaisseFcfa = BigDecimal.valueOf(7_500_000);

    @Column(name = "plafond_depense_unitaire_fcfa", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal plafondDepenseUnitaireFcfa = BigDecimal.valueOf(100_000);

    @Column(name = "solde_actuel_fcfa", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal soldeActuelFcfa = BigDecimal.ZERO;

    @Column(name = "caissier_titulaire_nom", nullable = false, length = 160)
    private String caissierTitulaireNom;

    @Column(name = "caissier_titulaire_matricule", length = 50)
    private String caissierTitulaireMatricule;

    @Column(name = "caissier_suppleant_nom", length = 160)
    private String caissierSuppleantNom;

    @Column(name = "caissier_suppleant_matricule", length = 50)
    private String caissierSuppleantMatricule;

    @Column(name = "regie_id")
    private UUID regieId;

    @Column(nullable = false)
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
        if (this.fondsDeCaisseFcfa == null) {
            this.fondsDeCaisseFcfa = BigDecimal.ZERO;
        }
        if (this.plafondEncaisseFcfa == null) {
            this.plafondEncaisseFcfa = BigDecimal.valueOf(7_500_000);
        }
        if (this.plafondDepenseUnitaireFcfa == null) {
            this.plafondDepenseUnitaireFcfa = BigDecimal.valueOf(100_000);
        }
        if (this.soldeActuelFcfa == null) {
            this.soldeActuelFcfa = BigDecimal.ZERO;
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
