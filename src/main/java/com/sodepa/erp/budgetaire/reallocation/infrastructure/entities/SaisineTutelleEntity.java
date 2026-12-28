package com.sodepa.erp.budgetaire.reallocation.infrastructure.entities;

import com.sodepa.erp.budgetaire.reallocation.application.Tutelle;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

/** Saisine d'une tutelle, faite hors de l'outil : l'ERP en garde la trace et attend la réponse (H-27). */
@Entity
@Table(name = "budget_reallocation_saisine")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class SaisineTutelleEntity {

    @Id
    private UUID id;

    @Column(name = "reallocation_id", nullable = false, updatable = false)
    private UUID reallocationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tutelle", nullable = false, length = 20, updatable = false)
    private Tutelle tutelle;

    @Column(name = "saisie_le", nullable = false, updatable = false)
    private LocalDate saisieLe;

    @Column(name = "reference_courrier", nullable = false, length = 100, updatable = false)
    private String referenceCourrier;

    @Column(name = "enregistree_par", nullable = false, length = 100, updatable = false)
    private String enregistreePar;

    @Column(name = "repondue_le")
    private LocalDate repondueLe;

    @Column(name = "reference_reponse", length = 100)
    private String referenceReponse;

    @Column(name = "reponse_enregistree_par", length = 100)
    private String reponseEnregistreePar;
}
