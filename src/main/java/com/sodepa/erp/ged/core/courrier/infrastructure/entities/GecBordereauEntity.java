package com.sodepa.erp.ged.core.courrier.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Bordereau de transmission physique ou d'expédition de courriers GEC.
 */
@Entity
@Table(name = "gec_bordereau", uniqueConstraints = {
        @UniqueConstraint(name = "uk_gec_bordereau_num", columnNames = {"numero_bordereau"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GecBordereauEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "numero_bordereau", nullable = false, length = 100)
    private String numeroBordereau;

    @Column(name = "type_bordereau", nullable = false, length = 30)
    private String typeBordereau;

    @Column(name = "unite_destinataire_code", length = 50)
    private String uniteDestinataireCode;

    @Column(name = "document_pdf_id")
    private UUID documentPdfId;

    @Column(name = "statut_remise", nullable = false, length = 30)
    private String statutRemise;

    @Column(name = "cree_par", nullable = false, length = 64)
    private String creePar;

    @Column(name = "genere_le", nullable = false)
    private Instant genereLe;
}
