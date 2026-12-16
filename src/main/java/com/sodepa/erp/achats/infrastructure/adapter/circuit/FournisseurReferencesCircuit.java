package com.sodepa.erp.achats.infrastructure.adapter.circuit;

import com.sodepa.erp.achats.infrastructure.entities.FournisseurEntity;
import com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository;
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

/** Fournisseurs actifs, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class FournisseurReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "FOURNISSEUR";

    private final FournisseurRepository fournisseurRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return fournisseurRepository.findByActifTrue().stream()
                .sorted(Comparator.comparing(FournisseurEntity::getRaisonSociale, String.CASE_INSENSITIVE_ORDER))
                .filter(f -> filtre.isEmpty()
                        || (f.getCode() != null && f.getCode().toLowerCase(Locale.ROOT).contains(filtre))
                        || (f.getRaisonSociale() != null && f.getRaisonSociale().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(FournisseurReferencesCircuit::option)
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
            return fournisseurRepository.findByCode(texte).map(FournisseurReferencesCircuit::option);
        }
        return uuid(texte).flatMap(fournisseurRepository::findById).map(FournisseurReferencesCircuit::option);
    }

    private static OptionReference option(FournisseurEntity f) {
        return new OptionReference(f.getId().toString(), f.getCode(), f.getCode() + " — " + f.getRaisonSociale());
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
