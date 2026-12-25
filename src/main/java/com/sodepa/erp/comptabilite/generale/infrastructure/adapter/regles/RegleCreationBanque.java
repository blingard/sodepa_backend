package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateBankInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.BanqueRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Création d'une banque : son compte doit exister au plan comptable ; une
 * banque de même nom est un doublon probable.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationBanque implements RegleDeCreation<CreateBankInput> {

    public static final String TYPE = "BANQUE";

    private final BanqueRepository banques;
    private final CompteRepository comptes;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreateBankInput f, Constats constats) {
        String compte = f.accountAccountingCode() != null ? f.accountAccountingCode().trim() : "";
        if (compte.isEmpty() || !comptes.existsByCode(compte)) {
            constats.refuser("accountAccountingCode", "COMPTE_INTROUVABLE",
                    "Le compte de banque « " + compte + " » n'existe pas dans le plan comptable.");
        }
    }

    @Override
    public Optional<CleDoublon> cle(CreateBankInput f) {
        return Optional.of(CleDoublon.probable("name", "nom de la banque", CleMetier.de(f.name())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, banques.memeNom(cle.valeur()));
    }
}
