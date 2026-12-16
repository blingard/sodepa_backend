package com.sodepa.erp.pastoral.infrastructure.adapter.circuit;

import com.sodepa.erp.pastoral.infrastructure.entities.PastoralRanchEntity;
import com.sodepa.erp.pastoral.infrastructure.repo.PastoralRanchRepository;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Ranches et stations pastorales, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class RanchReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "RANCH";

    private final PastoralRanchRepository ranchRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return ranchRepository.findByActifTrue().stream()
                .sorted(Comparator.comparing(PastoralRanchEntity::getNom, String.CASE_INSENSITIVE_ORDER))
                .filter(r -> filtre.isEmpty()
                        || (r.getCode() != null && r.getCode().toLowerCase(Locale.ROOT).contains(filtre))
                        || (r.getNom() != null && r.getNom().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(RanchReferencesCircuit::option)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        String texte = valeur.trim();
        if (cle == ReferenceCible.Cle.CODE) {
            return ranchRepository.findByCode(texte).map(RanchReferencesCircuit::option);
        }
        return uuid(texte).flatMap(ranchRepository::findById).map(RanchReferencesCircuit::option);
    }

    private static OptionReference option(PastoralRanchEntity r) {
        return new OptionReference(r.getId().toString(), r.getCode(), r.getCode() + " — " + r.getNom());
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
