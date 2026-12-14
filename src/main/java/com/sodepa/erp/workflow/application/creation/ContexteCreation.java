package com.sodepa.erp.workflow.application.creation;

import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Ce que la création reçoit en plus du formulaire.
 *
 * @param instanceId identifiant du dossier dont le circuit crée l'entité
 * @param makerId    compte qui a saisi l'entité
 * @param checkerId  compte qui a approuvé le circuit en dernier
 * @param fichiers   fichiers déposés avec la saisie, par champ
 */
public record ContexteCreation(UUID instanceId, UUID makerId, UUID checkerId, Map<String, MultipartFile> fichiers) {

    public ContexteCreation {
        fichiers = fichiers != null ? Map.copyOf(fichiers) : Map.of();
    }

    public Optional<MultipartFile> fichier(String champ) {
        return Optional.ofNullable(fichiers.get(champ));
    }
}
