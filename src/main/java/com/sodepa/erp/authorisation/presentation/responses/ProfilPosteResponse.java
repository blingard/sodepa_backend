package com.sodepa.erp.authorisation.presentation.responses;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.utils.Permissions;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Profil fonctionnel rattaché à un poste, avec les permissions qu'il transmet
 * aux titulaires du poste.
 *
 * @param id               identifiant du rattachement (pas celui du profil)
 * @param posteId          poste concerné
 * @param codeProfil       code du profil rattaché
 * @param libelleProfil    libellé du profil
 * @param profilActif      un profil désactivé reste rattaché mais ne transmet plus rien
 * @param permissions      permissions du profil
 * @param dateRattachement date du rattachement
 * @param rattachePar      auteur du rattachement ; absent pour un rattachement fait au démarrage
 */
public record ProfilPosteResponse(
        UUID id,
        UUID posteId,
        String codeProfil,
        String libelleProfil,
        boolean profilActif,
        Set<Permissions> permissions,
        Instant dateRattachement,
        UUID rattachePar) {

    public static ProfilPosteResponse depuis(ProfilPosteEntity rattachement) {
        return new ProfilPosteResponse(
                rattachement.getId(),
                rattachement.getPosteId(),
                rattachement.getProfil().getCode(),
                rattachement.getProfil().getLibelle(),
                rattachement.getProfil().isActif(),
                rattachement.getProfil().getPermissions() != null ? Set.copyOf(rattachement.getProfil().getPermissions()) : Set.of(),
                rattachement.getDateRattachement(),
                rattachement.getRattachePar());
    }
}
