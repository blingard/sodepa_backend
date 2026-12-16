package com.sodepa.erp.authorisation.infrastructure.adapter.circuit;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Profils fonctionnels actifs, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class ProfilFonctionnelReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "PROFIL_FONCTIONNEL";

    private final ProfilFonctionnelRepository profilFonctionnelRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return profilFonctionnelRepository.findByActifTrueOrderByCodeAsc().stream()
                .filter(p -> filtre.isEmpty()
                        || (p.getCode() != null && p.getCode().toLowerCase(Locale.ROOT).contains(filtre))
                        || (p.getLibelle() != null && p.getLibelle().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(ProfilFonctionnelReferencesCircuit::option)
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
            return profilFonctionnelRepository.findByCodeIgnoreCase(texte)
                    .map(ProfilFonctionnelReferencesCircuit::option);
        }
        return uuid(texte).flatMap(profilFonctionnelRepository::findById)
                .map(ProfilFonctionnelReferencesCircuit::option);
    }

    private static OptionReference option(ProfilFonctionnelEntity p) {
        return new OptionReference(p.getId().toString(), p.getCode(), p.getCode() + " — " + p.getLibelle());
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
