package com.sodepa.erp.budgetaire.transitoire.infrastructure.entities;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** * Autorisation d'engager les dépenses obligatoires avant la décision exécutoire
 * (US-BUD-223). Une par exercice : la modifier remplace sa liste de natures. */
@Entity
@Table(name = "budget_regime_transitoire")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class RegimeTransitoireEntity {

    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    /** Note ou décision qui l'autorise. */
    @Column(name = "reference_acte", nullable = false, length = 100)
    private String referenceActe;

    @Column(name = "motif", length = 1000)
    private String motif;

    @Column(name = "autorise_par", nullable = false, length = 100)
    private String autorisePar;

    @Column(name = "autorise_le", nullable = false)
    private Instant autoriseLe;

    @Column(name = "leve_par", length = 100)
    private String levePar;

    /** Levé avant la décision exécutoire ; nul tant qu'il s'applique. */
    @Column(name = "leve_le")
    private Instant leveLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Natures de dépense obligatoires. */
    @Builder.Default
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "budget_regime_transitoire_nature", joinColumns = @JoinColumn(name = "regime_id"))
    @Column(name = "nature_id", nullable = false)
    private Set<UUID> natures = new HashSet<>();

    public boolean enVigueur() {
        return leveLe == null;
    }
}
