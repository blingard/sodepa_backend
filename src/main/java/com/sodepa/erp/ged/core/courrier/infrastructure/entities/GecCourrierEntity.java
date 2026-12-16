package com.sodepa.erp.ged.core.courrier.infrastructure.entities;

import com.sodepa.erp.ged.core.domain.CourrierSens;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Spécialisation GEC d'un document logique GED pour le suivi postal et hiérarchique du courrier.
 */
@Entity
@Table(name = "gec_courrier", uniqueConstraints = {
        @UniqueConstraint(name = "uk_gec_courrier_doc", columnNames = {"document_id"}),
        @UniqueConstraint(name = "uk_gec_courrier_registre", columnNames = {"numero_registre"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GecCourrierEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id", nullable = false)
    private GedDocumentEntity document;

    @Enumerated(EnumType.STRING)
    @Column(name = "sens", nullable = false, length = 20)
    private CourrierSens sens;

    @Column(name = "numero_registre", nullable = false, length = 100)
    private String numeroRegistre;

    @Column(name = "canal", nullable = false, length = 40)
    private String canal;

    @Column(name = "priorite", nullable = false, length = 30)
    private String priorite;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "correspondant_id")
    private GecCorrespondantEntity correspondant;

    @Column(name = "reference_externe", length = 120)
    private String referenceExterne;

    @Column(name = "date_courrier", nullable = false)
    private LocalDate dateCourrier;

    @Column(name = "date_reception_envoi", nullable = false)
    private LocalDate dateReceptionEnvoi;

    @Column(name = "date_echeance_sla")
    private LocalDate dateEcheanceSla;

    @Column(name = "statut_traitement", nullable = false, length = 40)
    private String statutTraitement;

    @Column(name = "courrier_lie_id")
    private UUID courrierLieId;
}
