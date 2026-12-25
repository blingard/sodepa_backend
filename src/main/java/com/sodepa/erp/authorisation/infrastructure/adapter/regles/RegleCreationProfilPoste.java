package com.sodepa.erp.authorisation.infrastructure.adapter.regles;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.application.inputs.RattachementProfilInput;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Rattachement d'un profil à un poste : poste et profil existants, profil
 * actif, auteur hors du poste, séparation des tâches (refus sous leur champ).
 * La contrainte {@code uk_iam_profil_poste (poste_id, profil_id)} interdit le
 * même profil deux fois sur un poste : ce doublon est certain, il ne se force pas.
 */
@Component
public class RegleCreationProfilPoste implements RegleDeCreation<RattachementProfilInput> {

    public static final String TYPE = "PROFIL_POSTE";

    private final IamGouvernanceService iam;
    private final ProfilPosteRepository repository;

    public RegleCreationProfilPoste(IamGouvernanceService iam, ProfilPosteRepository repository) {
        this.iam = iam;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(RattachementProfilInput f, Constats constats) {
        iam.controlerRattachement(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(RattachementProfilInput f) {
        if (f.posteId() == null || CleMetier.normaliser(f.codeProfil()).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.certaine("codeProfil", "profil déjà rattaché à ce poste",
                CleMetier.de(f.posteId(), f.codeProfil())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeRattachement(cle.valeur()));
    }
}
