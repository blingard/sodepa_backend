package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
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

/** Comptes du plan comptable, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class ComptesReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "COMPTE";

    private final CompteRepository compteRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String texte = recherche != null ? recherche.trim() : "";
        return compteRepository.findByCodeContainingIgnoreCaseOrIntituleContainingIgnoreCaseOrderByCodeAsc(
                        texte, texte, PageRequest.of(0, Math.max(1, max)))
                .stream()
                .map(ComptesReferencesCircuit::option)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        if (cle == ReferenceCible.Cle.CODE) {
            return compteRepository.findByCode(valeur.trim()).map(ComptesReferencesCircuit::option);
        }
        return uuid(valeur).flatMap(compteRepository::findById).map(ComptesReferencesCircuit::option);
    }

    private static OptionReference option(CompteEntity c) {
        return new OptionReference(c.getId().toString(), c.getCode(), c.getCode() + " — " + c.getIntitule());
    }

    static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur.trim()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
