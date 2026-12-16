package com.sodepa.erp.paie.infrastructure.adapter.circuit;

import com.sodepa.erp.paie.infrastructure.entities.PeriodePaieEntity;
import com.sodepa.erp.paie.infrastructure.repo.PeriodePaieRepository;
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

/** Périodes de paie, pour les champs de circuit qui en désignent une. */
@Component
@RequiredArgsConstructor
public class PeriodePaieReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "PAIE_PERIODE";

    private final PeriodePaieRepository periodePaieRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return periodePaieRepository.findAll(Sort.by(Sort.Direction.DESC, "annee", "mois")).stream()
                .filter(p -> filtre.isEmpty()
                        || (p.getCode() != null && p.getCode().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(PeriodePaieReferencesCircuit::option)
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
            return periodePaieRepository.findByCode(texte).map(PeriodePaieReferencesCircuit::option);
        }
        return uuid(texte).flatMap(periodePaieRepository::findById).map(PeriodePaieReferencesCircuit::option);
    }

    private static OptionReference option(PeriodePaieEntity p) {
        return new OptionReference(p.getId().toString(), p.getCode(),
                p.getCode() + " (" + p.getStatut().name() + ")");
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
