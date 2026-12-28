package com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.TypeAnomalie;
import com.sodepa.erp.budgetaire.commun.ActionApresValidation;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.LiquidationEntity;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.repo.LiquidationRepository;
import com.sodepa.erp.comptabilite.generale.application.usecase.EcritureValidatedEvent;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.EcritureEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.LigneEcritureEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.EcritureRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Rapproche une écriture de charge validée de la liquidation qu'elle constate
 * (US-BUD-243).
 *
 * <p>
 * L'écriture ne change aucun montant du budget : le réalisé vient de la
 * liquidation, jamais de la comptabilité (RG-BUD-031). Le lien se fait par le
 * numéro de liquidation cité dans l'écriture, sinon par la facture qui lui sert
 * de pièce. Une charge sans l'un ni l'autre (amortissement, provision) ne
 * concerne pas le budget. Tout se passe après la validation : quoi qu'il
 * arrive ici, l'écriture reste validée (RG-BUD-039).
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RapprochementEcriture {

    private static final Pattern NUMERO = Pattern.compile("LIQ-\\d{4}-\\S+?-\\d{4}");

    private final EcritureRepository ecritureRepository;
    private final LiquidationRepository liquidationRepository;
    private final EngagementRepository engagementRepository;
    private final AnomalieAdapter anomalies;
    private final ActionApresValidation apresValidation;
    private final Clock horloge;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void ecritureValidee(EcritureValidatedEvent evenement) {
        EcritureEntity ecriture = evenement.getEcriture();
        apresValidation.executer("rapprochement de l'écriture " + ecriture.getNumeroPiece(), 
                () -> ecritureRepository.findById(ecriture.getId()).ifPresent(this::rapprocher),
                () -> signaler(ecriture, "n'a pas pu être rapprochée du budget"));
    }

    @Transactional
    public void rapprocher(EcritureEntity ecriture) {
        if (ecriture.getLignes().stream().noneMatch(RapprochementEcriture::estUneDepense)) {
            return;
        }
        Set<String> cites = numerosCites(ecriture);
        List<LiquidationEntity> constatees = new ArrayList<>();
        for (String numero : cites) {
            liquidationRepository.findByNumero(numero).ifPresentOrElse(constatees::add,
                    () -> signaler(ecriture, "cite la liquidation " + numero + ", qui n'existe pas"));
        }
        if (cites.isEmpty()) {
            constatees.addAll(liquidationRepository.findByReferenceFactureIgnoreCaseAndEtat(ecriture.getNumeroPiece(),
                    EtatLiquidation.PRONONCEE));
            Set<UUID> bons = constatees.stream().map(LiquidationEntity::getEngagementId).collect(Collectors.toSet());
            if (engagementRepository.findAllById(bons).stream().map(EngagementEntity::getBeneficiaire).distinct()
                    .count() > 1) {
                signaler(ecriture, "porte une référence de facture commune à plusieurs bénéficiaires : citez le numéro"
                        + " de la liquidation");
                return;
            }
        }
        for (LiquidationEntity l : constatees) {
            if (l.getEcritureId() == null) {
                l.setEcritureId(ecriture.getId());
                l.setEcriturePiece(ecriture.getNumeroPiece());
                l.setRapprocheeLe(horloge.instant());
                liquidationRepository.saveAndFlush(l);
                log.info("Liquidation {} rapprochée de l'écriture {}.", l.getNumero(), ecriture.getNumeroPiece());
            }
        }
    }

    /** Charge (classe 6) ou immobilisation (classe 2) débitée. */
    private static boolean estUneDepense(LigneEcritureEntity ligne) {
        String compte = ligne.getCompteCode();
        return compte != null && (compte.startsWith("6") || compte.startsWith("2"))
                && ligne.getDebit() != null && ligne.getDebit().signum() > 0;
    }

    private static Set<String> numerosCites(EcritureEntity ecriture) {
        Set<String> numeros = new LinkedHashSet<>();
        Stream.concat(Stream.of(ecriture.getNumeroPiece(), ecriture.getLibelle()),
                        ecriture.getLignes().stream().map(LigneEcritureEntity::getLibelleLigne)).filter(Objects::nonNull)
                .forEach(texte -> NUMERO.matcher(texte).results().map(MatchResult::group).forEach(numeros::add));
        return numeros;
    }

    private void signaler(EcritureEntity ecriture, String quoi) {
        anomalies.signaler(TypeAnomalie.ECRITURE_NON_RAPPROCHEE, ecriture.getNumeroPiece(),
                "L'écriture " + ecriture.getNumeroPiece() + " (" + ecriture.getLibelle() + ") " + quoi + ".");
    }
}
