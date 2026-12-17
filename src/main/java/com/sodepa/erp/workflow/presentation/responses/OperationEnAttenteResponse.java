package com.sodepa.erp.workflow.presentation.responses;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Ce qu'un circuit écrira à sa fin : une entité saisie à une étape (CREATION),
 * ou des champs modifiés sur l'entité du circuit (MODIFICATION).
 *
 * @param statut  EN_ATTENTE, EXECUTEE, SIMULEE (circuit d'essai) ou ABANDONNEE (circuit rejeté)
 * @param champs  description des champs, avec leur valeur, pour qui peut corriger la saisie ; sinon vide
 */
public record OperationEnAttenteResponse(
        UUID id,
        String nature,
        String typeEntite,
        String typeEntiteLibelle,
        Integer ordreEtape,
        String etapeIntitule,
        List<Valeur> valeurs,
        List<Fichier> fichiers,
        String saisiParNom,
        Instant dateSaisie,
        String statut,
        String entiteId,
        String message,
        List<ChampModifiableResponse> champs,
        String motifDoublon,
        List<java.util.Map<String, Object>> ressemblances) {

    /** Valeur saisie, avec ce qu'il faut afficher (libellé de l'entité désignée, par exemple). */
    public record Valeur(String cle, String libelle, Object valeur, String affichage) {
    }

    public record Fichier(String champ, String nom, Long taille) {
    }
}
