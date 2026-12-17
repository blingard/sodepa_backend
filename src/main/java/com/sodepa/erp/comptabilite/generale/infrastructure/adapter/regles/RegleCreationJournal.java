package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateJournalInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.JournalRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** Création d'un journal : le code reste choisi dans la liste fixe, et n'existe qu'une fois. */
@Component
@RequiredArgsConstructor
public class RegleCreationJournal implements RegleDeCreation<CreateJournalInput> {

    public static final String TYPE = "JOURNAL";

    private final JournalRepository journaux;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreateJournalInput f, Constats constats) {
        // Le code et l'intitulé sont contrôlés par la validation du formulaire ; rien d'autre n'est désigné.
    }

    @Override
    public Optional<CleDoublon> cle(CreateJournalInput f) {
        return f.code() == null ? Optional.empty()
                : Optional.of(CleDoublon.certaine("code", "code journal", CleMetier.de(f.code().name())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, journaux.memeCode(cle.valeur()));
    }
}
