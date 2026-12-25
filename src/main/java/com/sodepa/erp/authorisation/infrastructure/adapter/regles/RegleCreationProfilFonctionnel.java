package com.sodepa.erp.authorisation.infrastructure.adapter.regles;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.presentation.requests.DemandeProfilFonctionnelRequest;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Création d'un profil fonctionnel : libellé renseigné, permissions sans
 * conflit de séparation des tâches entre elles (refus sous leur champ). Un
 * profil de même libellé est un doublon probable. Le code
 * ({@code PF-AAAA-NNNN}) est attribué à la création réelle.
 */
@Component
public class RegleCreationProfilFonctionnel implements RegleDeCreation<DemandeProfilFonctionnelRequest> {

    public static final String TYPE = "PROFIL_FONCTIONNEL";

    private final IamGouvernanceService iam;
    private final ProfilFonctionnelRepository repository;

    public RegleCreationProfilFonctionnel(IamGouvernanceService iam, ProfilFonctionnelRepository repository) {
        this.iam = iam;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(DemandeProfilFonctionnelRequest f, Constats constats) {
        iam.controlerCreationProfil(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(DemandeProfilFonctionnelRequest f) {
        return Optional.of(CleDoublon.probable("libelle", "libellé du profil", CleMetier.de(f.libelle())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeLibelle(cle.valeur()));
    }
}
