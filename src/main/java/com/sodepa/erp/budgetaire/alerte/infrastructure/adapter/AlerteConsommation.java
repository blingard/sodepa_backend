package com.sodepa.erp.budgetaire.alerte.infrastructure.adapter;

import com.sodepa.erp.budgetaire.alerte.infrastructure.entities.AlerteEntity;
import com.sodepa.erp.budgetaire.alerte.infrastructure.repo.AlerteRepository;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.execution.application.OperationEnregistree;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;

/**
 * Prévient quand l'engagé d'une ligne atteint 80 % puis 100 % de son crédit
 * (US-BUD-225, RG-BUD-034). Les seuils sont des paramètres du budget.
 */
@Component
@RequiredArgsConstructor
public class AlerteConsommation {

    private final AlerteRepository alerteRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final LignesDepense lignes;
    private final DestinatairesBudget destinataires;
    private final ParametresEnVigueur parametres;
    private final ApplicationEventPublisher evenements;
    private final Clock horloge;

    @Transactional
    public void controler(OperationEnregistree operation) {
        LocalDate aujourdhui = LocalDate.now(horloge);
        List<Integer> seuils = Stream.of(CodeParametre.ALERTE_CONSOMMATION_PREMIERE,
                CodeParametre.ALERTE_CONSOMMATION_SECONDE).map(p -> parametres.valeur(p, aujourdhui).intValue()).toList();
        for (OperationEnregistree.Ligne ligne : operation.lignes()) {
            if (ligne.creditOuvert() <= 0 || ligne.engageApres() < ligne.engageAvant()) {
                continue;
            }
            int taux = BigDecimal.valueOf(ligne.engageApres()).multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(ligne.creditOuvert()), RoundingMode.DOWN).intValue();
            List<Integer> franchis = seuils.stream().filter(s -> taux >= s)
                    .filter(s -> !alerteRepository.existsByLigneIdAndSeuil(ligne.ligneId(), s)).toList();
            if (!franchis.isEmpty()) {
                franchis.forEach(s -> alerteRepository.save(AlerteEntity.builder().id(UUID.randomUUID())
                        .ligneId(ligne.ligneId()).seuil(s).taux(taux).signaleeLe(horloge.instant()).build()));
                alerteRepository.flush();
                prevenir(ligne, taux);
            }
        }
    }

    /** Un seul message, même si la ligne franchit les deux seuils d'un coup. */
    private void prevenir(OperationEnregistree.Ligne ligne, int taux) {
        UUID structureId = ligneRepository.findById(ligne.ligneId()).orElseThrow().getStructureId();
        Set<UUID> comptes = new HashSet<>(destinataires.postes(DestinatairesBudget.POSTE_CHEF_BUDGET));
        comptes.addAll(destinataires.serviceEngagement(lignes.structure(structureId)));
        if (!comptes.isEmpty()) {
            evenements.publishEvent(new MessageBudget(comptes, "Consommation du crédit", "Ligne "
                    + lignes.nommer(List.of(ligne.ligneId())).get(ligne.ligneId()) + " à " + taux
                    + " %. Disponible : " + fcfa(ligne.disponible()) + "."));
        }
    }
}
