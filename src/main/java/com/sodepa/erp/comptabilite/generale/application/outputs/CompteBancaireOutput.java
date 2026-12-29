package com.sodepa.erp.comptabilite.generale.application.outputs;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteBancaireEntity;

import java.time.Instant;
import java.util.UUID;

/**
 * Représentation REST d'un compte bancaire SODEPA (M36).
 */
public record CompteBancaireOutput(
        UUID id,
        UUID banqueId,
        String banqueCode,
        String banqueNom,
        String numeroCompte,
        String ribComplet,
        String iban,
        String agence,
        String titulaire,
        String signataires,
        String uniteOrganisationnelleCode,
        String compteComptableCode,
        String devise,
        String chequiersInfo,
        boolean actif,
        Instant createdAt,
        Instant updatedAt
) {
    public static CompteBancaireOutput from(CompteBancaireEntity entity) {
        return new CompteBancaireOutput(
                entity.getId(),
                entity.getBanque().getId(),
                entity.getBanque().getCode(),
                entity.getBanque().getNom(),
                entity.getNumeroCompte(),
                entity.getRibComplet(),
                entity.getIban(),
                entity.getAgence(),
                entity.getTitulaire(),
                entity.getSignataires(),
                entity.getUniteOrganisationnelleCode(),
                entity.getCompteComptableCode(),
                entity.getDevise(),
                entity.getChequiersInfo(),
                entity.isActif(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
