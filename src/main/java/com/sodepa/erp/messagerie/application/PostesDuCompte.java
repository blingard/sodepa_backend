package com.sodepa.erp.messagerie.application;

import java.util.Set;
import java.util.UUID;

/**
 * Postes qu'occupe aujourd'hui le titulaire d'un compte (titulaire, intérim,
 * adjoint…) : ils ouvrent les boîtes partagées qui leur sont rattachées.
 */
@FunctionalInterface
public interface PostesDuCompte {

    /** Identifiants des postes occupés ce jour ; vide pour un compte sans employé ni affectation. */
    Set<UUID> occupes(UUID utilisateurId);
}
