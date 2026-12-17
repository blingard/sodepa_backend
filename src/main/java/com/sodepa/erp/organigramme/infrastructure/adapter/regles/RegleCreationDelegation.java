package com.sodepa.erp.organigramme.infrastructure.adapter.regles;

import com.sodepa.erp.organigramme.application.inputs.CreerDelegationInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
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
 * Délégation de signature : totale et sans plafond, entre deux employés
 * distincts et existants, sur une période cohérente (refus sous leur champ).
 * La délégation n'a pas de code. Une délégation active et non échue du même
 * délégant au même délégataire est un doublon probable : seule la délégation
 * totale est appliquée, la seconde ne transmettrait rien de plus.
 */
@Component
public class RegleCreationDelegation implements RegleDeCreation<CreerDelegationInput> {

    public static final String TYPE = "DELEGATION_SIGNATURE";

    private final ObjectFactory<OrganigrammeAdapter> organigramme;
    private final DelegationPouvoirRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationDelegation(ObjectFactory<OrganigrammeAdapter> organigramme, DelegationPouvoirRepository repository) {
        this.organigramme = organigramme;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerDelegationInput f, Constats constats) {
        organigramme.getObject().controlerCreationDelegation(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(CreerDelegationInput f) {
        if (f.delegantId() == null || f.delegataireId() == null) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("delegataireId", "délégation en cours entre ces deux comptes",
                CleMetier.de(f.delegantId(), f.delegataireId())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.enCoursEntreLesMemesComptes(cle.valeur()));
    }
}
