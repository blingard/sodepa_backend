package com.sodepa.erp.achats.infrastructure.adapter.circuit;

import com.sodepa.erp.achats.infrastructure.entities.MarcheDossierEntity;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Dossiers de marché, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class MarcheDossierReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "MARCHE_DOSSIER";

    private final MarcheDossierRepository marcheDossierRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return marcheDossierRepository.findAll(Sort.by(Sort.Direction.DESC, "dateCreation")).stream()
                .filter(d -> filtre.isEmpty()
                        || (d.getNumeroDossier() != null && d.getNumeroDossier().toLowerCase(Locale.ROOT).contains(filtre))
                        || (d.getObjet() != null && d.getObjet().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(MarcheDossierReferencesCircuit::option)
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
            return marcheDossierRepository.findByNumeroDossier(texte).map(MarcheDossierReferencesCircuit::option);
        }
        return uuid(texte).flatMap(marcheDossierRepository::findById).map(MarcheDossierReferencesCircuit::option);
    }

    private static OptionReference option(MarcheDossierEntity d) {
        return new OptionReference(d.getId().toString(), d.getNumeroDossier(),
                d.getNumeroDossier() + " — " + d.getObjet());
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
