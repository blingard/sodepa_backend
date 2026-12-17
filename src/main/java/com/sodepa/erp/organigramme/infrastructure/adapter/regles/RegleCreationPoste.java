package com.sodepa.erp.organigramme.infrastructure.adapter.regles;

import com.sodepa.erp.organigramme.application.inputs.CreerPosteInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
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
 * Création d'un poste : unité de rattachement existante et active, poste N+1
 * existant et non supprimé (refus sous leur champ) ; un poste non supprimé de
 * même intitulé dans la même unité est un doublon probable. Le code
 * ({@code PST-AAAA-NNNN}) est attribué à la création réelle.
 */
@Component
public class RegleCreationPoste implements RegleDeCreation<CreerPosteInput> {

    public static final String TYPE = "POSTE";

    private final ObjectFactory<OrganigrammeAdapter> organigramme;
    private final PosteRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationPoste(ObjectFactory<OrganigrammeAdapter> organigramme, PosteRepository repository) {
        this.organigramme = organigramme;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerPosteInput f, Constats constats) {
        organigramme.getObject().controlerCreationPoste(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(CreerPosteInput f) {
        if (f.uniteOrganisationnelleId() == null || CleMetier.normaliser(f.intitule()).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("intitule", "intitulé du poste dans la même unité",
                CleMetier.de(f.uniteOrganisationnelleId(), f.intitule())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeIntituleDansLUnite(cle.valeur()));
    }
}
