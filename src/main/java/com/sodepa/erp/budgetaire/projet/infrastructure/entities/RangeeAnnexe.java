package com.sodepa.erp.budgetaire.projet.infrastructure.entities;

import com.sodepa.erp.budgetaire.projet.application.PartieAnnexe;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Rangée d'un plan annexé. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class RangeeAnnexe {

    @Enumerated(EnumType.STRING)
    @Column(name = "partie", nullable = false, length = 20)
    private PartieAnnexe partie;

    @Column(name = "libelle", nullable = false, length = 255)
    private String libelle;

    /** Montants séparés par des points-virgules : ils ne se lisent qu'ensemble. */
    @Column(name = "montants", nullable = false, length = 500)
    private String montants;

    public static RangeeAnnexe de(PartieAnnexe partie, String libelle, List<Long> montants) {
        return new RangeeAnnexe(partie, libelle, montants.stream().map(String::valueOf).collect(Collectors.joining(";")));
    }

    public List<Long> valeurs() {
        return Arrays.stream(montants.split(";")).map(Long::valueOf).toList();
    }
}
