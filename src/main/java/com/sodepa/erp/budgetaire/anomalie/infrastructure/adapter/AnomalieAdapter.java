package com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter;

import com.sodepa.erp.budgetaire.anomalie.application.inputs.ListerAnomaliesInput;
import com.sodepa.erp.budgetaire.anomalie.application.inputs.TraiterAnomalieInput;
import com.sodepa.erp.budgetaire.anomalie.application.outputs.AnomalieOutput;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.AnomalieEntity;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.EtatAnomalie;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.TypeAnomalie;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.repo.AnomalieRepository;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Anomalies d'échange avec les autres modules (US-BUD-216, US-BUD-243).
 *
 * <p>
 * Le même incident signalé de nouveau incrémente l'anomalie ouverte au lieu
 * d'en créer une autre : le chef du budget garde une liste lisible, et n'est
 * prévenu qu'une fois.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AnomalieAdapter {

    private final AnomalieRepository anomalieRepository;
    private final DestinatairesBudget destinataires;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    /** Enregistre l'incident et prévient le chef du budget. Sans habilitation : c'est le système qui signale. */
    @Transactional
    public void signaler(TypeAnomalie type, String reference, String message) {
        String texte = message.length() <= 1000 ? message : message.substring(0, 999) + "…";
        Optional<AnomalieEntity> ouverte = anomalieRepository.findFirstByTypeAndReferenceAndEtat(type, reference,
                EtatAnomalie.OUVERTE);
        if (ouverte.isPresent()) {
            AnomalieEntity a = ouverte.get();
            a.setOccurrences(a.getOccurrences() + 1);
            a.setMessage(texte);
            a.setSignaleeLe(horloge.instant());
            anomalieRepository.saveAndFlush(a);
            return;
        }
        anomalieRepository.saveAndFlush(AnomalieEntity.builder().id(UUID.randomUUID()).type(type).reference(reference)
                .message(texte).etat(EtatAnomalie.OUVERTE).signaleeLe(horloge.instant()).occurrences(1).build());
        Set<UUID> chef = destinataires.postes(DestinatairesBudget.POSTE_CHEF_BUDGET);
        if (!chef.isEmpty()) {
            evenements.publishEvent(new MessageBudget(chef, type.libelle(), texte));
        }
        log.warn("Budget, anomalie {} : {}", type, texte);
    }

    @Transactional(readOnly = true)
    public PageRecord<AnomalieOutput> lister(ListerAnomaliesInput input) {
        utilsService.hasPermission(Permissions.TRAITER_BUDGET_ANOMALIE);

        Page<AnomalieEntity> page = anomalieRepository.findByEtat(
                input.etat() == null ? EtatAnomalie.OUVERTE : input.etat(),
                CircuitReferentielBudgetaire.page(input.pageable(), Sort.by(Sort.Direction.DESC, "signaleeLe")));
        NomsActeurs noms = circuit.noms(page.stream().map(AnomalieEntity::getTraiteePar));
        return CircuitReferentielBudgetaire.versPageRecord(page.map(a -> sortie(a, noms)));
    }

    /** Clôt l'anomalie en disant comment elle a été régularisée. */
    @Transactional
    public AnomalieOutput traiter(TraiterAnomalieInput input) {
        utilsService.hasPermission(Permissions.TRAITER_BUDGET_ANOMALIE);

        String commentaire = texte(input.commentaire(), 1000, "COMMENTAIRE_OBLIGATOIRE",
                "Dites comment l'anomalie a été régularisée.");
        AnomalieEntity a = anomalieRepository.findById(input.anomalieId())
                .orElseThrow(() -> new RessourceIntrouvableException("Cette anomalie n'existe pas."));
        if (a.getEtat() == EtatAnomalie.TRAITEE) {
            throw new ConflitMetierException("ANOMALIE_DEJA_TRAITEE", "Cette anomalie est déjà traitée.");
        }
        a.setEtat(EtatAnomalie.TRAITEE);
        a.setTraiteePar(utilsService.getCurrentUserData().userId());
        a.setTraiteeLe(horloge.instant());
        a.setCommentaire(commentaire);
        return sortie(anomalieRepository.saveAndFlush(a), circuit.noms(Stream.of(a.getTraiteePar())));
    }

    private static AnomalieOutput sortie(AnomalieEntity a, NomsActeurs noms) {
        return new AnomalieOutput(a.getId(), a.getType(), a.getType().libelle(), a.getReference(), a.getMessage(),
                a.getEtat(), a.getSignaleeLe(), a.getOccurrences(), noms.de(a.getTraiteePar()), a.getTraiteeLe(),
                a.getCommentaire());
    }
}
