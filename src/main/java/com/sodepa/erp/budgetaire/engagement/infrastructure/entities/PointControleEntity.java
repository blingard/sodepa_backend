package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** * Point de la liste de contrôle a priori d'un type de dépense (US-BUD-206).
 * Ajouté ou retiré sous maker-checker ; les bons déjà établis gardent la liste
 * de leur établissement. */
@Entity
@Table(name = "budget_point_controle")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PointControleEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_depense", nullable = false, length = 30, updatable = false)
    private TypeDepense typeDepense;

    @Column(name = "libelle", nullable = false, length = 255, updatable = false)
    private String libelle;

    @Column(name = "ordre", nullable = false)
    private Integer ordre;

    @Column(name = "actif", nullable = false)
    private boolean actif;

    @Column(name = "motif_desactivation", length = 1000)
    private String motifDesactivation;

    @Column(name = "demande_creation_id", updatable = false)
    private UUID demandeCreationId;

    @Column(name = "cree_par", nullable = false, length = 100, updatable = false)
    private String creePar;

    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @Column(name = "valide_par", nullable = false, length = 100, updatable = false)
    private String validePar;

    @Column(name = "valide_le", nullable = false, updatable = false)
    private Instant valideLe;

    @Column(name = "modifie_par", length = 100)
    private String modifiePar;

    @Column(name = "modifie_le")
    private Instant modifieLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
