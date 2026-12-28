package com.sodepa.erp.budgetaire.ecart.infrastructure.entities;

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

/** Cause d'un écart, donnée pour une ligne et un mois (US-BUD-403). */
@Entity
@Table(name = "budget_ecart_explication")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ExplicationEcartEntity {

    @Id
    private UUID id;

    @Column(name = "ligne_id", nullable = false, updatable = false)
    private UUID ligneId;

    /** Mois de l'exercice de la ligne, de 1 à 12. */
    @Column(name = "mois", nullable = false, updatable = false)
    private Integer mois;

    /** L'explication d'une économie ne vaut pas pour un dépassement apparu depuis. */
    @Enumerated(EnumType.STRING)
    @Column(name = "nature", nullable = false, length = 20)
    private NatureEcart nature;

    @Column(name = "cause", nullable = false, length = 2000)
    private String cause;

    @Column(name = "saisie_par", nullable = false, length = 100)
    private String saisiePar;

    @Column(name = "saisie_le", nullable = false)
    private Instant saisieLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
