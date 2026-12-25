package com.sodepa.erp.authorisation.infrastructure.adapter.regles;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.authorisation.presentation.requests.DemandeRegleSodRequest;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Création d'une règle de séparation des tâches : libellé, type connu, deux
 * éléments renseignés et distincts (refus sous leur champ). Une règle active
 * de même type sur la même paire d'éléments, dans un ordre ou l'autre, est un
 * doublon probable. Le code ({@code RS-AAAA-NNNN}) est attribué à la création réelle.
 */
@Component
public class RegleCreationRegleSod implements RegleDeCreation<DemandeRegleSodRequest> {

    public static final String TYPE = "REGLE_SOD";

    private final IamGouvernanceService iam;
    private final RegleSodRepository repository;

    public RegleCreationRegleSod(IamGouvernanceService iam, RegleSodRepository repository) {
        this.iam = iam;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(DemandeRegleSodRequest f, Constats constats) {
        iam.controlerCreationRegleSod(f, constats);
    }

    /**
     * Type, puis les deux éléments dans l'ordre des octets (celui de
     * {@code COLLATE "C"} en base) : A contre B vaut B contre A.
     */
    @Override
    public Optional<CleDoublon> cle(DemandeRegleSodRequest f) {
        String a = CleMetier.normaliser(f.elementA());
        String b = CleMetier.normaliser(f.elementB());
        if (a.isEmpty() || b.isEmpty()) {
            return Optional.empty();
        }
        String type = f.typeIncompatibilite() == null || f.typeIncompatibilite().isBlank()
                ? "PERMISSION_VS_PERMISSION" : f.typeIncompatibilite();
        return Optional.of(CleDoublon.probable("elementA", "règle de même type sur les mêmes éléments",
                CleMetier.de(type, a.compareTo(b) <= 0 ? a : b, a.compareTo(b) <= 0 ? b : a)));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memesElements(cle.valeur()));
    }
}
