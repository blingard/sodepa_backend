package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles;

import com.sodepa.erp.comptabilite.generale.application.inputs.SaisieEcritureInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.EcritureAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.EcritureRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import com.sodepa.erp.share.erreurs.ApiException;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Saisie d'une écriture : journal actif, comptes et tiers connus, équilibre,
 * période ouverte ; une écriture du même journal, à la même date et de même
 * libellé est un doublon probable.
 */
@Component
public class RegleCreationEcriture implements RegleDeCreation<SaisieEcritureInput> {

    public static final String TYPE = "ECRITURE";

    private final EcritureAdapter ecritures;
    private final EcritureRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationEcriture(@Lazy EcritureAdapter ecritures, EcritureRepository repository) {
        this.ecritures = ecritures;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(SaisieEcritureInput f, Constats constats) {
        try {
            ecritures.controlerSaisie(f);
        } catch (ApiException e) {
            constats.refuser(null, e.getCode(), e.getMessage());
        }
    }

    @Override
    public Optional<CleDoublon> cle(SaisieEcritureInput f) {
        if (f.journalId() == null || f.dateComptable() == null) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("libelle", "journal, date et libellé",
                CleMetier.de(f.journalId().toString(), f.dateComptable(), f.libelle())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeJournalDateLibelle(cle.valeur()));
    }
}
