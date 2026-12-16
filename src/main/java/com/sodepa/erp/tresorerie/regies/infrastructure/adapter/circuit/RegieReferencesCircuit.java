package com.sodepa.erp.tresorerie.regies.infrastructure.adapter.circuit;

import com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieEntity;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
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

/** Régies d'avances et caisses de trésorerie, pour les champs de circuit qui en désignent une. */
@Component
@RequiredArgsConstructor
public class RegieReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "REGIE";

    private final TresorerieRegieRepository regieRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return regieRepository.findByActifTrue().stream()
                .sorted(Comparator.comparing(TresorerieRegieEntity::getNom, String.CASE_INSENSITIVE_ORDER))
                .filter(r -> filtre.isEmpty()
                        || (r.getCode() != null && r.getCode().toLowerCase(Locale.ROOT).contains(filtre))
                        || (r.getNom() != null && r.getNom().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(RegieReferencesCircuit::option)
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
            return regieRepository.findByCode(texte).map(RegieReferencesCircuit::option);
        }
        return uuid(texte).flatMap(regieRepository::findById).map(RegieReferencesCircuit::option);
    }

    private static OptionReference option(TresorerieRegieEntity r) {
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
