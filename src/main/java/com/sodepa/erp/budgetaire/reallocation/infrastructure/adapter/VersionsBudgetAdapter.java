package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerLignesVersionInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.BudgetRectifieOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.LigneVersionOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.VersionRectifieeEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.ReallocationRepository;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.VersionRectifieeRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Versions d'un budget exécutoire : le budget initial, puis une version
 * rectifiée par réallocation (US-BUD-307, RG-BUD-033).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VersionsBudgetAdapter {

    private static final Set<EtatExercice> AVEC_VERSIONS = EnumSet.of(EtatExercice.EXECUTOIRE, EtatExercice.CLOS);

    private static final List<Colonne<LigneVersionOutput>> LIGNES = List.of(
            Colonne.texte("Ligne", 24, LigneVersionOutput::reference),
            Colonne.texte("Libellé", 40, LigneVersionOutput::libelle),
            Colonne.texte("Structure", 24, LigneVersionOutput::structure),
            Colonne.montant("Crédit initial", LigneVersionOutput::creditInitial),
            Colonne.montant("Écart", LigneVersionOutput::ecart),
            Colonne.montant("Crédit rectifié", LigneVersionOutput::credit));

    private final VersionRectifieeRepository versionRepository;
    private final ReallocationRepository reallocationRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final DossierReallocation dossier;
    private final LignesDepense lignesDepense;
    private final PerimetreBudgetaire perimetre;
    private final CircuitReferentielBudgetaire circuit;
    private final ExportListe export;
    private final UtilsService utilsService;

    /** De la version en vigueur au budget initial ; vide tant que le budget n'est pas exécutoire. */
    public List<BudgetRectifieOutput> listerVersions(int annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);

        ExerciceBudgetaireEntity exercice = exercice(annee);
        if (!AVEC_VERSIONS.contains(exercice.getEtat())) {
            return List.of();
        }
        List<VersionRectifieeEntity> rectifiees = versionRepository.findByExerciceIdOrderByRangDesc(exercice.getId());
        Map<UUID, ReallocationOutput> demandes = dossier.fiches(reallocationRepository.findAllById(rectifiees.stream()
                        .map(VersionRectifieeEntity::getReallocationId).toList())).stream()
                .collect(Collectors.toMap(ReallocationOutput::id, Function.identity()));
        NomsActeurs noms = circuit.noms(Stream.concat(Stream.of(exercice.getRenduExecutoirePar()),
                rectifiees.stream().map(VersionRectifieeEntity::getEtabliePar)));
        Perimetre portee = perimetre.courant();
        List<BudgetRectifieOutput> versions = new ArrayList<>();
        for (VersionRectifieeEntity v : rectifiees) {
            ReallocationOutput r = demandes.get(v.getReallocationId());
            // Une version concerne tout le budget ; la demande qui l'a établie, les seules structures qu'elle touche.
            boolean visible = portee.couvre(r.source().structureId()) || portee.couvre(r.cible().structureId());
            versions.add(new BudgetRectifieOutput(v.getRang(), v.getEtablieLe(), noms.de(v.getEtabliePar()),
                    versions.isEmpty(), visible ? r.id() : null, visible ? r.numero() : null, visible ? r.objet() : null,
                    visible ? r.montant() : null, visible ? r.source().reference() : null,
                    visible ? r.cible().reference() : null));
        }
        versions.add(new BudgetRectifieOutput(0, exercice.getRenduExecutoireLe(), noms.de(exercice.getRenduExecutoirePar()),
                versions.isEmpty(), null, null, null, null, null, null));
        return versions;
    }

    /** Crédit de chaque ligne du périmètre dans cette version, comparé au budget voté. */
    public PageRecord<LigneVersionOutput> listerLignesVersion(ListerLignesVersionInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);

        ExerciceBudgetaireEntity exercice = exercice(input.annee());
        // Le budget initial précède toute réallocation : aucune opération n'est comptée.
        long derniereOperation = input.rang() == 0 && AVEC_VERSIONS.contains(exercice.getEtat()) ? 0
                : versionRepository.numeroDeLaDerniereOperation(exercice.getId(), input.rang())
                .orElseThrow(() -> new RessourceIntrouvableException("Le budget " + input.annee()
                        + " n'a pas de version " + input.rang() + "."));
        Perimetre portee = perimetre.courant();
        Page<Object[]> page = versionRepository.credits(exercice.getId(), derniereOperation, input.modifiees(),
                portee.toutes(), portee.pourRequete(),
                CircuitReferentielBudgetaire.page(input.pageable(), Sort.unsorted()));
        Map<UUID, String> structures = lignesDepense.structures(page.stream().map(l -> (UUID) l[5])
                .collect(Collectors.toSet()));
        return CircuitReferentielBudgetaire.versPageRecord(page.map(l -> new LigneVersionOutput((UUID) l[0],
                l[1] + " × " + l[3], l[2] + " / " + l[4], structures.get((UUID) l[5]), (Long) l[6], (Long) l[7],
                (Long) l[7] - (Long) l[6])));
    }

    public FichierExport exporterLignesVersion(ExporterListeInput<ListerLignesVersionInput> input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);

        ListerLignesVersionInput f = input.filtres();
        List<String> contexte = new ArrayList<>(List.of(f.modifiees() ? "Lignes modifiées par une réallocation"
                : "Toutes les lignes"));
        if (!perimetre.courant().toutes()) {
            contexte.add("Limité aux structures du périmètre de l'éditeur");
        }
        return export.exporter("budget-" + f.annee() + "-version-" + f.rang(), "Budget " + f.annee()
                        + (f.rang() == 0 ? " initial" : " rectifié, version n° " + f.rang()), input.format(), LIGNES, contexte,
                page -> listerLignesVersion(new ListerLignesVersionInput(f.annee(), f.rang(), f.modifiees(), page)));
    }

    private ExerciceBudgetaireEntity exercice(int annee) {
        return exerciceRepository.findByAnnee(annee)
                .orElseThrow(() -> new RessourceIntrouvableException("Le budget " + annee + " n'existe pas."));
    }
}
