package com.sodepa.erp.organigramme.infrastructure.adapter.circuit;

import com.sodepa.erp.organigramme.infrastructure.entities.StatutUnite;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Unités organisationnelles, pour les champs de circuit qui en désignent une.
 * La recherche n'en propose que d'actives ; une unité inactive reste trouvée
 * par sa valeur, pour l'affichage de ce qui a été saisi.
 */
@Component
@RequiredArgsConstructor
public class UnitesReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "UNITE_ORGANISATIONNELLE";

    private final UniteOrganisationnelleRepository uniteRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String texte = recherche != null ? recherche.trim() : "";
        return uniteRepository.rechercherParCodeOuIntitule(texte, StatutUnite.INACTIF, PageRequest.of(0, Math.max(1, max)))
                .stream()
                .map(UnitesReferencesCircuit::option)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        if (cle == ReferenceCible.Cle.CODE) {
            return uniteRepository.findByCode(valeur.trim()).map(UnitesReferencesCircuit::option);
        }
        return uuid(valeur).flatMap(uniteRepository::findById).map(UnitesReferencesCircuit::option);
    }

    private static OptionReference option(UniteOrganisationnelleEntity u) {
        return new OptionReference(u.getId().toString(), u.getCode(), u.getCode() + " — " + u.getIntitule());
    }

    static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur.trim()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
