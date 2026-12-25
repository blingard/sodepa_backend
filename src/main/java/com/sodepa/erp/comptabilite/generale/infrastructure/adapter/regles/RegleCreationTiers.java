package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateTiersInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.TiersRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Création d'un tiers : compte collectif au plan, coordonnées complètes (la
 * fiche ne s'enregistre pas sans elles) ; un tiers de même raison sociale est
 * un doublon probable.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationTiers implements RegleDeCreation<CreateTiersInput> {

    public static final String TYPE = "TIERS";

    private final TiersRepository tiers;
    private final CompteRepository comptes;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreateTiersInput f, Constats constats) {
        String compte = f.compteCollectifCode() != null ? f.compteCollectifCode().trim() : "";
        if (compte.isEmpty() || !comptes.existsByCode(compte)) {
            constats.refuser("compteCollectifCode", "COMPTE_INTROUVABLE",
                    "Le compte « " + compte + " » n'existe pas dans le plan comptable.");
        }
        if (vide(f.adresse())) {
            constats.refuser("adresse", "TIERS_COORDONNEES_MANQUANTES", "L'adresse du tiers est exigée.");
        }
        if (vide(f.telephone())) {
            constats.refuser("telephone", "TIERS_COORDONNEES_MANQUANTES", "Le téléphone du tiers est exigé.");
        }
        if (vide(f.email())) {
            constats.refuser("email", "TIERS_COORDONNEES_MANQUANTES", "L'e-mail du tiers est exigé.");
        }
    }

    @Override
    public Optional<CleDoublon> cle(CreateTiersInput f) {
        return Optional.of(CleDoublon.probable("raisonSociale", "raison sociale", CleMetier.de(f.raisonSociale())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, tiers.memeRaisonSociale(cle.valeur()));
    }

    private static boolean vide(String valeur) {
        return valeur == null || valeur.isBlank();
    }
}
