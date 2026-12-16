package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateJournalInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.JournalAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.JournalRepository;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.CodeJournal;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Création d'un journal comptable, actif, par une étape de circuit. */
@Component
@RequiredArgsConstructor
public class JournalCreateurCircuit
        implements CreateurEntite<JournalCreateurCircuit.CreationJournalCircuit> {

    public record CreationJournalCircuit(
            @NotNull CodeJournal code,
            @NotBlank @Size(max = 255) String intitule,
            @NotBlank @Size(max = 50) String typeJournal
    ) {
    }

    private final JournalAdapter journalAdapter;
    private final JournalRepository journalRepository;

    @Override
    public String type() {
        return "JOURNAL";
    }

    @Override
    public Class<CreationJournalCircuit> formulaire() {
        return CreationJournalCircuit.class;
    }

    @Override
    public void verifier(CreationJournalCircuit f) {
        if (journalRepository.findByCode(f.code()).isPresent()) {
            throw new RequeteInvalideException("JOURNAL_CODE_EXISTANT",
                    "Un journal existe déjà avec le code " + f.code() + ".");
        }
    }

    @Override
    public String creer(CreationJournalCircuit f, ContexteCreation contexte) {
        return journalAdapter.creerDepuisCircuit(
                new CreateJournalInput(f.code(), f.intitule().trim(), f.typeJournal().trim()),
                contexte.makerId()).toString();
    }
}
