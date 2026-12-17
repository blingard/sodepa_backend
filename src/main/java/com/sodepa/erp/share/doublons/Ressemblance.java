package com.sodepa.erp.share.doublons;

import java.util.UUID;

/**
 * Ce qui ressemble à l'entité qu'on veut créer : une fiche déjà en base, une
 * demande ou une saisie de circuit qui attend sa validation.
 *
 * @param origine    {@link #EXISTANT}, {@link #DEMANDE} ou {@link #SAISIE_CIRCUIT}
 * @param type       type de l'entité (ex. {@code BANQUE})
 * @param id         identifiant de la fiche, de la demande ou de la saisie
 * @param libelle    ce qui permet de la reconnaître
 * @param instanceId circuit qui porte la demande ou la saisie ; vide pour une fiche
 */
public record Ressemblance(String origine, String type, String id, String libelle, UUID instanceId) {

    public static final String EXISTANT = "EXISTANT";
    public static final String DEMANDE = "DEMANDE";
    public static final String SAISIE_CIRCUIT = "SAISIE_CIRCUIT";

    public static Ressemblance existant(String type, Object id, String libelle) {
        return new Ressemblance(EXISTANT, type, String.valueOf(id), libelle, null);
    }
}
