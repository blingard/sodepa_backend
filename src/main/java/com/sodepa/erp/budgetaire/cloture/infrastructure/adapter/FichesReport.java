package com.sodepa.erp.budgetaire.cloture.infrastructure.adapter;

import com.sodepa.erp.budgetaire.cloture.application.outputs.ReportOutput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ReportOutput.LigneReportOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.EtatReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.LigneReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.ReportEntity;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.ligne.application.LigneSuivie;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Fiches des reports, leurs bons et leurs lignes lus en une fois. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FichesReport {

    private final EngagementRepository engagementRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final LignesDepense lignes;
    private final CircuitReferentielBudgetaire circuit;

    public List<ReportOutput> de(List<ReportEntity> reports) {
        if (reports.isEmpty()) {
            return List.of();
        }
        Map<UUID, EngagementEntity> bons = engagementRepository.findAllById(reports.stream()
                        .flatMap(r -> Stream.of(r.getEngagementId(), r.getEngagementReporteId())).filter(Objects::nonNull)
                        .collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(EngagementEntity::getId, Function.identity()));
        Map<UUID, String> structures = lignes.structures(bons.values().stream().map(EngagementEntity::getStructureId)
                .collect(Collectors.toSet()));
        Set<UUID> ligneIds = reports.stream().flatMap(r -> r.getLignes().stream())
                .flatMap(l -> Stream.of(l.ligneSourceId(), l.ligneCibleId())).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, LigneSuivie> suivies = ligneIds.isEmpty() ? Map.of() : ligneRepository.suivies(ligneIds).stream()
                .collect(Collectors.toMap(LigneSuivie::id, Function.identity()));
        NomsActeurs noms = circuit.noms(reports.stream().flatMap(r -> Stream.of(r.getProposePar(), r.getDecidePar())));
        return reports.stream().map(r -> {
            EngagementEntity be = bons.get(r.getEngagementId());
            EngagementEntity reporte = bons.get(r.getEngagementReporteId());
            return new ReportOutput(r.getId(), r.getNature(), r.getEtat(), be.getId(), be.getNumero(), be.getObjet(),
                    structures.get(be.getStructureId()), r.getMontant(), r.getLignes().stream()
                    .map(l -> ligne(l, suivies.get(l.ligneSourceId()), suivies.get(l.ligneCibleId()))).toList(),
                    r.getEtat() == EtatReport.PROPOSE && r.getLignes().stream().anyMatch(l -> l.ligneCibleId() == null),
                    r.getEngagementReporteId(), reporte == null ? null : reporte.getNumero(), r.getMotifRefus(),
                    noms.de(r.getProposePar()), r.getProposeLe(), noms.de(r.getDecidePar()), r.getDecideLe());
        }).toList();
    }

    private static LigneReportOutput ligne(LigneReport l, LigneSuivie source, LigneSuivie cible) {
        return new LigneReportOutput(l.ligneSourceId(), nom(source), source.structureId(), l.ligneCibleId(),
                cible == null ? null : nom(cible), l.montant());
    }

    private static String nom(LigneSuivie ligne) {
        return ligne.reference() + " — " + ligne.libelle();
    }
}
