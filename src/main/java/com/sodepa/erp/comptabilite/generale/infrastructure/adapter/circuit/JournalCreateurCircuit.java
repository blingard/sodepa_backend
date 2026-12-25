package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateJournalInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.JournalAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles.RegleCreationJournal;
import com.sodepa.erp.share.doublons.RegleDeCreation;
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
    private final RegleCreationJournal regleJournal;

    @Override
    public String type() {
        return "JOURNAL";
    }

    @Override
    public Class<CreationJournalCircuit> formulaire() {
        return CreationJournalCircuit.class;
    }

    /** Même contrôle que l'API : code journal libre. */
    @Override
    public RegleDeCreation<CreationJournalCircuit> regle() {
        return regleJournal.pour(f -> new CreateJournalInput(f.code(), f.intitule(), f.typeJournal()));
    }

    @Override
    public String creer(CreationJournalCircuit f, ContexteCreation contexte) {
        return journalAdapter.creerDepuisCircuit(
                new CreateJournalInput(f.code(), f.intitule().trim(), f.typeJournal().trim()),
                contexte.makerId()).toString();
    }
}
