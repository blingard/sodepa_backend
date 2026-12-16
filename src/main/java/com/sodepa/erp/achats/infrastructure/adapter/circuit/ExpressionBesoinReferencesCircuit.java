package com.sodepa.erp.achats.infrastructure.adapter.circuit;

import com.sodepa.erp.achats.infrastructure.entities.ExpressionBesoinEntity;
import com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository;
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

/** Expressions de besoin, pour les champs de circuit qui en désignent une. */
@Component
@RequiredArgsConstructor
public class ExpressionBesoinReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "EXPRESSION_BESOIN";

    private final ExpressionBesoinRepository expressionBesoinRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return expressionBesoinRepository.findAll(Sort.by(Sort.Direction.DESC, "dateCreation")).stream()
                .filter(e -> filtre.isEmpty()
                        || (e.getNumero() != null && e.getNumero().toLowerCase(Locale.ROOT).contains(filtre))
                        || (e.getMotif() != null && e.getMotif().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(ExpressionBesoinReferencesCircuit::option)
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
            return expressionBesoinRepository.findByNumero(texte).map(ExpressionBesoinReferencesCircuit::option);
        }
        return uuid(texte).flatMap(expressionBesoinRepository::findById).map(ExpressionBesoinReferencesCircuit::option);
    }

    private static OptionReference option(ExpressionBesoinEntity e) {
        return new OptionReference(e.getId().toString(), e.getNumero(), e.getNumero() + " — " + e.getMotif());
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
