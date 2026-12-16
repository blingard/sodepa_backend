package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.JournalEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.JournalRepository;
import com.sodepa.erp.utils.CodeJournal;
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

/** Journaux comptables, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class JournalReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "JOURNAL";

    private final JournalRepository journalRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return journalRepository.findAll(Sort.by(Sort.Direction.ASC, "intitule")).stream()
                .filter(j -> Boolean.TRUE.equals(j.getActif()))
                .filter(j -> filtre.isEmpty()
                        || (j.getCode() != null && j.getCode().name().toLowerCase(Locale.ROOT).contains(filtre))
                        || (j.getIntitule() != null && j.getIntitule().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(JournalReferencesCircuit::option)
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
            try {
                return journalRepository.findByCode(CodeJournal.valueOf(texte.toUpperCase(Locale.ROOT)))
                        .map(JournalReferencesCircuit::option);
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        }
        return uuid(texte).flatMap(journalRepository::findById).map(JournalReferencesCircuit::option);
    }

    private static OptionReference option(JournalEntity j) {
        String code = j.getCode() != null ? j.getCode().name() : "";
        return new OptionReference(j.getId().toString(), code, code + " — " + j.getIntitule());
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
