package com.sodepa.erp.budgetaire.cloture.infrastructure.adapter;

import com.sodepa.erp.budgetaire.cloture.application.outputs.ResteOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.EtatReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReste;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.ReportEntity;
import com.sodepa.erp.budgetaire.cloture.infrastructure.repo.ReportRepository;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EncaissementEntity;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import com.sodepa.erp.budgetaire.recette.infrastructure.repo.EncaissementRepository;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.VisaBudgetaireEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Restes d'un exercice, et ce qui les empêche encore de se clore (US-BUD-407). */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RestesExercice {

    private final ReportRepository reportRepository;
    private final EncaissementRepository encaissementRepository;
    private final LignesDepense lignes;

    public List<ResteOutput> lire(ExerciceBudgetaireEntity exercice, List<ReportEntity> reports) {
        List<VisaBudgetaireEntity> visas = reportRepository.misesDeCote(exercice.getId());
        List<EngagementEntity> bons = reportRepository.bonsNonSoldes(exercice.getId());
        List<EncaissementEntity> encaissements = encaissementRepository
                .findByEtatInAndDateEncaissementBetweenOrderByDateEncaissement(EnumSet.of(EtatEncaissement.A_IMPUTER),
                        exercice.getDateDebut(), exercice.getDateFin());
        Map<UUID, String> structures = lignes.structures(Stream.of(visas.stream().map(VisaBudgetaireEntity::getStructureId),
                        bons.stream().map(EngagementEntity::getStructureId),
                        encaissements.stream().map(EncaissementEntity::getStructureId)).flatMap(Function.identity())
                .filter(Objects::nonNull).collect(Collectors.toSet()));

        List<ResteOutput> restes = new ArrayList<>();
        visas.forEach(v -> restes.add(reste(NatureReste.MISE_DE_COTE, v.getId(), v.getNumero(), v.getObjet(), null,
                structures.get(v.getStructureId()), v.getMontant(), false, false)));
        bons.stream().filter(b -> b.resteALiquider() > 0).forEach(b -> restes.add(reste(NatureReste.ENGAGEMENT,
                b.getId(), b.getNumero(), b.getObjet(), b.getBeneficiaire(), structures.get(b.getStructureId()),
                b.resteALiquider(), false, reportable(b)
                        && report(reports, b, NatureReport.ENGAGEMENT, EtatReport.PROPOSE).isEmpty())));
        bons.stream().filter(b -> b.resteAPayer() > 0).forEach(b -> {
            boolean reporte = report(reports, b, NatureReport.PAIEMENT, EtatReport.DECIDE).isPresent();
            restes.add(reste(NatureReste.PAIEMENT, b.getId(), b.getNumero(), b.getObjet(), b.getBeneficiaire(),
                    structures.get(b.getStructureId()), b.resteAPayer(), reporte, !reporte
                            && report(reports, b, NatureReport.PAIEMENT, EtatReport.PROPOSE).isEmpty()));
        });
        encaissements.forEach(e -> restes.add(reste(NatureReste.ENCAISSEMENT, e.getId(), e.getReference(),
                e.getNatureIndiquee(), e.getPayeur(), e.getStructureId() == null ? e.getUniteIndiquee()
                        : structures.get(e.getStructureId()), e.getMontant(), false, false)));
        return restes;
    }

    /**
     * Un bon signé se reporte. L'avance d'une caisse se justifie ou se rend
     * avant la clôture, et la paie d'un mois ne passe pas à l'année suivante.
     */
    static boolean reportable(EngagementEntity be) {
        return be.getEtat().liquidable() && be.getTypeDepense() != TypeDepense.CAISSE_B
                && be.getTypeDepense() != TypeDepense.PAIE;
    }

    private static Optional<ReportEntity> report(List<ReportEntity> reports, EngagementEntity be, NatureReport nature,
                                                 EtatReport etat) {
        return reports.stream().filter(r -> r.getEngagementId().equals(be.getId()) && r.getNature() == nature
                && r.getEtat() == etat).findFirst();
    }

    private static ResteOutput reste(NatureReste nature, UUID id, String numero, String objet, String tiers,
                                     String structure, long montant, boolean traite, boolean reportable) {
        return new ResteOutput(nature, nature.libelle(), id, numero, objet, tiers, structure, montant, traite,
                reportable);
    }
}
