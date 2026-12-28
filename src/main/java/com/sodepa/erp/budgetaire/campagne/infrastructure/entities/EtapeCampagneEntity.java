package com.sodepa.erp.budgetaire.campagne.infrastructure.entities;

import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

/** Échéance et accomplissement d'une étape ; son intitulé vient de {@link EtapeCampagne}. */
@Entity
@Table(name = "budget_campagne_etape")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class EtapeCampagneEntity {

    @Id
    private UUID id;

    @Column(name = "campagne_id", nullable = false, updatable = false)
    private UUID campagneId;

    @Column(name = "numero", nullable = false, updatable = false)
    private int numero;

    /** Jours ouvrés depuis l'échéance précédente. */
    @Column(name = "delai", nullable = false)
    private int delai;

    @Column(name = "echeance", nullable = false)
    private LocalDate echeance;

    @Column(name = "faite_le")
    private LocalDate faiteLe;

    /** Nul si l'ERP l'a constatée sans utilisateur. */
    @Column(name = "faite_par", length = 100)
    private String faitePar;

    @Column(name = "observation", length = 2000)
    private String observation;

    @Column(name = "relancee_le")
    private LocalDate relanceeLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public EtapeCampagne etape() {
        return EtapeCampagne.de(numero);
    }
}
