package com.sodepa.erp.budgetaire.engagement.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtapeSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.SignatureEngagementRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Bons d'engagement à viser, à signer ou à refuser (US-BUD-207 à US-BUD-209).
 *
 * <p>
 * Une personne ne franchit qu'une étape d'un même circuit, même si un intérim
 * lui donne deux pouvoirs (RG-BUD-035), et l'auteur du bon ne le signe pas
 * (RG-BUD-021).
 * </p>
 */
@Service
@RequiredArgsConstructor
public class SignatureEngagementAdapter {

    private final EngagementRepository engagementRepository;
    private final SignatureEngagementRepository signatureRepository;
    private final CircuitSignatureEngagement signatures;
    private final DossierEngagement dossiers;
    private final PerimetreBudgetaire perimetre;
    private final UtilsService utilsService;

    /** Boîte de réception du signataire : les bons arrivés à son étape, les plus anciens d'abord. */
    @Transactional(readOnly = true)
    public List<EngagementOutput> aSigner() {
        utilsService.hasPermission(Permissions.TRAITER_BUDGET_ENGAGEMENT);

        Set<EtapeSignature> miennes = Arrays.stream(EtapeSignature.values()).filter(e -> e != EtapeSignature.SERVICE)
                .filter(e -> utilsService.detientUnePermission(e.permission())).collect(Collectors.toSet());
        if (miennes.isEmpty()) {
            return List.of();
        }
        Perimetre portee = perimetre.courant();
        return dossiers.fiches(engagementRepository.aDecider(miennes, moi(), portee.toutes(), portee.pourRequete()));
    }

    /** Vise l'étape attendue, ou signe si c'est la dernière. */
    @Transactional
    public EngagementDetailOutput signer(UUID engagementId) {
        utilsService.hasPermission(Permissions.TRAITER_BUDGET_ENGAGEMENT);

        EngagementEntity be = aDecider(engagementId);
        signatures.franchir(be);
        return dossiers.detail(be);
    }

    @Transactional
    public EngagementDetailOutput refuser(MotifEngagementInput input) {
        utilsService.hasPermission(Permissions.TRAITER_BUDGET_ENGAGEMENT);

        String motif = texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif du refus.");
        EngagementEntity be = aDecider(input.engagementId());
        signatures.refuser(be, motif);
        return dossiers.detail(be);
    }

    private EngagementEntity aDecider(UUID engagementId) {
        EngagementEntity be = dossiers.aModifier(engagementId);
        if (be.getEtat() != EtatEngagement.EN_SIGNATURE) {
            throw DossierEngagement.refusEtat(be, "n'attend pas de signature");
        }
        if (!utilsService.detientUnePermission(be.getEtape().permission())) {
            throw new ConflitMetierException("PAS_VOTRE_ETAPE", "Le bon " + be.getNumero() + " attend : "
                    + be.getEtape().libelle() + ".", Map.of("etape", be.getEtape()));
        }
        String moi = moi();
        if (moi.equals(be.getEtabliPar())) {
            throw new ConflitMetierException("SIGNATURE_PAR_SON_AUTEUR", "Vous avez établi le bon " + be.getNumero()
                    + " : une autre personne le vise et le signe (règle des quatre yeux).");
        }
        if (signatureRepository.findByEngagementId(be.getId()).stream()
                .anyMatch(s -> s.getCycle().equals(be.getCycle()) && s.getActeur().equals(moi))) {
            throw new ConflitMetierException("DEUX_ETAPES_MEME_PERSONNE", "Vous avez déjà franchi une étape du circuit "
                    + "de ce bon : une autre personne traite celle-ci (RG-BUD-035).");
        }
        return be;
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
