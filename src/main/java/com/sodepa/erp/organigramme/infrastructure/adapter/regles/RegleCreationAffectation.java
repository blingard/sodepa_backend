package com.sodepa.erp.organigramme.infrastructure.adapter.regles;

import com.sodepa.erp.organigramme.application.inputs.AffecterCollaborateurInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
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
 * Affectation d'un employé à un poste : employé présent, poste existant,
 * période cohérente, un seul poste de titulaire, effectif budgété (refus sous
 * leur champ). L'affectation n'a pas de code. Une affectation en cours du même
 * employé sur le même poste est un doublon probable : la nouvelle la
 * chevaucherait, quel que soit son type.
 */
@Component
public class RegleCreationAffectation implements RegleDeCreation<AffecterCollaborateurInput> {

    public static final String TYPE = "AFFECTATION_POSTE";

    private final ObjectFactory<OrganigrammeAdapter> organigramme;
    private final AffectationPosteRepository repository;

    /** L'adaptateur applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationAffectation(ObjectFactory<OrganigrammeAdapter> organigramme, AffectationPosteRepository repository) {
        this.organigramme = organigramme;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(AffecterCollaborateurInput f, Constats constats) {
        organigramme.getObject().controlerCreationAffectation(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(AffecterCollaborateurInput f) {
        if (f.employeId() == null || f.posteId() == null) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("posteId", "affectation en cours du même employé sur ce poste",
                CleMetier.de(f.employeId(), f.posteId())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.enCoursSurLeMemePoste(cle.valeur()));
    }
}
