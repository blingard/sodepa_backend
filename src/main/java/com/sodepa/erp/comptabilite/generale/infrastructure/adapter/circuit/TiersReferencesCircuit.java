package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.TiersEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.TiersRepository;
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

/** Tiers et partenaires commerciaux actifs, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class TiersReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "TIERS";

    private final TiersRepository tiersRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return tiersRepository.findAllByActifIsTrueOrderByRaisonSocialeAsc().stream()
                .filter(t -> filtre.isEmpty()
                        || (t.getCode() != null && t.getCode().toLowerCase(Locale.ROOT).contains(filtre))
                        || (t.getRaisonSociale() != null && t.getRaisonSociale().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(TiersReferencesCircuit::option)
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
            return tiersRepository.findByCode(texte).map(TiersReferencesCircuit::option);
        }
        return uuid(texte).flatMap(tiersRepository::findById).map(TiersReferencesCircuit::option);
    }

    private static OptionReference option(TiersEntity t) {
        return new OptionReference(t.getId().toString(), t.getCode(), t.getCode() + " — " + t.getRaisonSociale());
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
