package com.sodepa.erp.ged.core.courrier.infrastructure.entities;

import com.sodepa.erp.ged.core.domain.ImputationActionType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Imputation hiérarchique ou sous-imputation arborescente d'un courrier vers une unité ou un poste.
 */
@Entity
@Table(name = "gec_imputation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GecImputationEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "courrier_id", nullable = false)
    private GecCourrierEntity courrier;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_imputation_id")
    private GecImputationEntity parentImputation;

    @Column(name = "emetteur_id", nullable = false, length = 64)
    private String emetteurId;

    @Column(name = "unite_destinataire_code", nullable = false, length = 50)
    private String uniteDestinataireCode;

    @Column(name = "poste_destinataire_code", length = 50)
    private String posteDestinataireCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_action", nullable = false, length = 30)
    private ImputationActionType typeAction;

    @Column(name = "instruction", columnDefinition = "text")
    private String instruction;

    @Column(name = "date_echeance")
    private LocalDate dateEcheance;

    @Column(name = "statut", nullable = false, length = 30)
    private String statut;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "traitee_le")
    private Instant traiteeLe;
}
