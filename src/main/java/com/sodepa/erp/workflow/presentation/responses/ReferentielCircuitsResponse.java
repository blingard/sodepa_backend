package com.sodepa.erp.workflow.presentation.responses;

import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;

import java.util.List;
import java.util.UUID;

/**
 * Ce qu'il faut pour configurer un circuit, en un appel : les listes à choix
 * de l'éditeur. Ne demande que les permissions des circuits, pas celles de
 * l'organigramme ou des comptes, dont l'éditeur ne lit que le nom.
 */
public record ReferentielCircuitsResponse(
        List<Metier> metiers,
        List<Unite> unites,
        List<Poste> postes,
        List<Compte> comptes,
        List<Permission> permissions,
        List<EntiteCircuitResponse> entites,
        List<Operation> operations) {

    /** Opération sous circuit qu'un circuit « Opération métier » peut valider. */
    public record Operation(String code, String libelle) {
    }

    public record Metier(UUID id, String code, String titre, WorkflowDomaine domaine, boolean actif) {
    }

    public record Unite(UUID id, String code, String intitule) {
    }

    /** @param titulaires noms des titulaires actuels, pour savoir qui recevra la tâche */
    public record Poste(UUID id, String code, String intitule, String uniteIntitule, List<String> titulaires) {
    }

    public record Compte(UUID id, String username, String nomComplet) {
    }

    public record Permission(String code, String description) {
    }
}
