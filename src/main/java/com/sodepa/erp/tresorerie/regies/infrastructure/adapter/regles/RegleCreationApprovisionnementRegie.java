package com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles;

import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieApprovisionnementRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.tresorerie.regies.presentation.requests.CreerDemandeApprovisionnementRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Demande d'approvisionnement de régie : régie existante et active, plafond
 * autorisé respecté (refus sous leur champ). Une demande de la même régie qui
 * attend encore les signatures du DAF ou du DG est un doublon probable : la
 * caisse serait réapprovisionnée deux fois. Le numéro
 * ({@code APPROV-<régie>-AAAA-NNNN}) est attribué à la création réelle.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationApprovisionnementRegie implements RegleDeCreation<CreerDemandeApprovisionnementRequest> {

    public static final String TYPE = "REGIE_APPROVISIONNEMENT";

    private final TresorerieRegieApprovisionnementRepository repository;
    private final TresorerieRegieRepository regies;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerDemandeApprovisionnementRequest f, Constats constats) {
        if (f.getRegieId() == null) {
            return;
        }
        regies.findById(f.getRegieId()).ifPresentOrElse(regie -> {
            if (!regie.isActif()) {
                constats.refuser("regieId", "REGIE_INACTIVE", "La régie " + regie.getCode() + " est inactive.");
            } else if (f.getMontantDemandeFcfa() != null && regie.getSoldeActuelFcfa() != null
                    && regie.getPlafondAutoriseFcfa() != null
                    && regie.getSoldeActuelFcfa().add(f.getMontantDemandeFcfa()).compareTo(regie.getPlafondAutoriseFcfa()) > 0) {
                constats.refuser("montantDemandeFcfa", "PLAFOND_REGIE_DEPASSE",
                        "Le montant demandé porterait la régie " + regie.getCode() + " au-delà de son plafond autorisé.");
            }
        }, () -> constats.refuser("regieId", "REGIE_INTROUVABLE", "La régie désignée n'existe pas."));
    }

    @Override
    public Optional<CleDoublon> cle(CreerDemandeApprovisionnementRequest f) {
        if (f.getRegieId() == null) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("regieId", "demande d'approvisionnement de cette régie en attente de signatures",
                CleMetier.de(f.getRegieId())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.enAttenteMemeRegie(cle.valeur()));
    }
}
