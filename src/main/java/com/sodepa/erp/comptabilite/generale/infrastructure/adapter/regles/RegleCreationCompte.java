package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateCompteInput;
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
 * Création d'un compte : le numéro reste saisi (c'est le plan SYSCOHADA) et
 * ne peut exister deux fois ; le compte parent, s'il est donné, doit exister.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationCompte implements RegleDeCreation<CreateCompteInput> {

    public static final String TYPE = "COMPTE";

    private final CompteRepository comptes;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreateCompteInput f, Constats constats) {
        String parent = f.parentCode() != null ? f.parentCode().trim() : "";
        if (!parent.isEmpty() && !comptes.existsByCode(parent)) {
            constats.refuser("parentCode", "COMPTE_INTROUVABLE",
                    "Le compte parent « " + parent + " » n'existe pas dans le plan comptable.");
        }
    }

    @Override
    public Optional<CleDoublon> cle(CreateCompteInput f) {
        return Optional.of(CleDoublon.certaine("code", "numéro de compte", CleMetier.de(f.code())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, comptes.memeNumero(cle.valeur()));
    }
}
