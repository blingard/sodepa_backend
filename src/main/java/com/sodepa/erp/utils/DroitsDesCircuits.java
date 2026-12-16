package com.sodepa.erp.utils;

import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Ce que les circuits en service changent aux droits d'un compte.
 * <p>
 * Un circuit qui désigne ses lanceurs fait foi pour le droit de créer ce sur
 * quoi il porte : les personnes désignées le reçoivent, les autres le perdent,
 * d'où qu'il leur vienne. Les désignés reçoivent aussi de quoi consulter ce
 * qu'ils créent ; personne ne perd un droit de consulter.
 * </p>
 */
public interface DroitsDesCircuits {

    Effet AUCUN = new Effet(Set.of(), Map.of());

    /**
     * @param regis    permissions de créer que des circuits régissent pour ce compte : aucune autre source ne compte
     * @param accordes permissions que le compte reçoit d'un circuit, avec l'intitulé de celui-ci
     */
    record Effet(Set<Permissions> regis, Map<Permissions, String> accordes) {
    }

    /**
     * @param compteId compte dont on calcule les droits
     * @param postes   postes qu'il occupe, et ceux qu'une délégation en cours lui transmet
     */
    Effet effet(UUID compteId, Collection<PosteEntity> postes);
}
