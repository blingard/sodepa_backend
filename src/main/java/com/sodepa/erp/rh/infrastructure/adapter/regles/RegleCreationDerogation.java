package com.sodepa.erp.rh.infrastructure.adapter.regles;

import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.organigramme.presentation.requests.AccorderDerogationRequest;
import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Octroi d'une dérogation de permission : période cohérente, bénéficiaire
 * existant et hors comptes racines (refus sous leur champ). La dérogation n'a
 * pas de code. Une dérogation active et non échue de la même permission au
 * même compte est un doublon probable : la nouvelle la chevaucherait.
 */
@Component
public class RegleCreationDerogation implements RegleDeCreation<AccorderDerogationRequest> {

    public static final String TYPE = "DEROGATION_PERMISSION";

    private final ObjectFactory<RhService> rh;
    private final DerogationPermissionRepository repository;

    /** Le service RH applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationDerogation(ObjectFactory<RhService> rh, DerogationPermissionRepository repository) {
        this.rh = rh;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(AccorderDerogationRequest f, Constats constats) {
        rh.getObject().controlerCreationDerogation(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(AccorderDerogationRequest f) {
        if (f.getUtilisateurId() == null || f.getPermission() == null) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("permission", "dérogation en cours de la même permission à ce compte",
                CleMetier.de(f.getUtilisateurId(), f.getPermission().name())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.enCoursMemePermission(cle.valeur()));
    }
}
