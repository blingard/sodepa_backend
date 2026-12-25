package com.sodepa.erp.authorisation.infrastructure.adapter.regles;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.application.inputs.AttributionProfilInput;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Attribution d'un profil à un compte : compte et profil existants, puis les
 * règles de l'attribution (nature et activité du compte, fin d'accès, terme,
 * profil actif et non réservé, séparation des tâches), chacune sous son champ.
 *
 * <p>L'attribution n'a ni code ni clé de doublon : le même profil déjà
 * attribué au compte est un refus certain ({@code PROFIL_DEJA_ATTRIBUE}), et
 * une seule demande attend à la fois sur un même compte.</p>
 */
@Component
public class RegleCreationProfilCompte implements RegleDeCreation<AttributionProfilInput> {

    public static final String TYPE = "PROFIL_COMPTE";

    private final IamGouvernanceService iam;

    public RegleCreationProfilCompte(IamGouvernanceService iam) {
        this.iam = iam;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(AttributionProfilInput f, Constats constats) {
        iam.controlerAttribution(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(AttributionProfilInput f) {
        return Optional.empty();
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return List.of();
    }
}
