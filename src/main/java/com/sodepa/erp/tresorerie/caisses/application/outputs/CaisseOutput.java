package com.sodepa.erp.tresorerie.caisses.application.outputs;

import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.CaisseEntity;
import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.TypeCaisse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

/**
 * Représentation REST d'une fiche de caisse SODEPA (M37).
 */
public record CaisseOutput(
        UUID id,
        String code,
        String libelle,
        TypeCaisse typeCaisse,
        String uniteOrganisationnelleCode,
        String uniteOrganisationnelleNom,
        String compteComptableCode,
        String devise,
        BigDecimal fondsDeCaisseFcfa,
        BigDecimal plafondEncaisseFcfa,
        BigDecimal plafondDepenseUnitaireFcfa,
        BigDecimal soldeActuelFcfa,
        BigDecimal tauxUtilisationPlafond,
        boolean alerteDepassementPlafond,
        String caissierTitulaireNom,
        String caissierTitulaireMatricule,
        String caissierSuppleantNom,
        String caissierSuppleantMatricule,
        UUID regieId,
        boolean actif,
        Instant createdAt,
        Instant updatedAt
) {
    public static CaisseOutput from(CaisseEntity entity) {
        BigDecimal plafond = entity.getPlafondEncaisseFcfa() != null
                ? entity.getPlafondEncaisseFcfa()
                : BigDecimal.ZERO;
        BigDecimal solde = entity.getSoldeActuelFcfa() != null
                ? entity.getSoldeActuelFcfa()
                : BigDecimal.ZERO;

        BigDecimal taux = plafond.compareTo(BigDecimal.ZERO) > 0
                ? solde.multiply(BigDecimal.valueOf(100))
                        .divide(plafond, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        boolean alerte = plafond.compareTo(BigDecimal.ZERO) > 0
                && solde.compareTo(plafond) > 0;

        return new CaisseOutput(
                entity.getId(),
                entity.getCode(),
                entity.getLibelle(),
                entity.getTypeCaisse(),
                entity.getUniteOrganisationnelleCode(),
                entity.getUniteOrganisationnelleNom(),
                entity.getCompteComptableCode(),
                entity.getDevise(),
                entity.getFondsDeCaisseFcfa(),
                plafond,
                entity.getPlafondDepenseUnitaireFcfa(),
                solde,
                taux,
                alerte,
                entity.getCaissierTitulaireNom(),
                entity.getCaissierTitulaireMatricule(),
                entity.getCaissierSuppleantNom(),
                entity.getCaissierSuppleantMatricule(),
                entity.getRegieId(),
                entity.isActif(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
