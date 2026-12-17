package com.sodepa.erp.organigramme.infrastructure.adapter.regles;

import com.sodepa.erp.organigramme.application.inputs.CreerUniteInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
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
 * Création d'une unité organisationnelle : unité parente et type de structure
 * existants (refus sous leur champ) ; une unité active de même intitulé sous
 * le même parent est un doublon probable. Le code ({@code UO-AAAA-NNNN}) est
 * attribué à la création réelle.
 */
@Component
public class RegleCreationUnite implements RegleDeCreation<CreerUniteInput> {

    public static final String TYPE = "UNITE_ORGANISATIONNELLE";

    private final ObjectFactory<OrganigrammeAdapter> organigramme;
    private final UniteOrganisationnelleRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationUnite(ObjectFactory<OrganigrammeAdapter> organigramme, UniteOrganisationnelleRepository repository) {
        this.organigramme = organigramme;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerUniteInput f, Constats constats) {
        organigramme.getObject().controlerCreationUnite(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(CreerUniteInput f) {
        if (CleMetier.normaliser(f.intitule()).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("intitule", "intitulé de l'unité sous le même parent",
                CleMetier.de(f.parentId(), f.intitule())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeIntituleSousLeMemeParent(cle.valeur()));
    }
}
