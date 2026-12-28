package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.Taux;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.projet.application.VoletBudget;
import com.sodepa.erp.budgetaire.projet.application.inputs.ComparerVersionsInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterComparaisonInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ComparaisonOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ComparaisonOutput.EcartVersions;
import com.sodepa.erp.budgetaire.projet.application.outputs.ComparaisonOutput.LigneComparee;
import com.sodepa.erp.budgetaire.projet.application.outputs.VersionBudgetaireOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.NomsDimensions.Noms;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.VersionsBudget.Combinaison;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;

/** Compare deux versions d'un budget (US-BUD-513). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ComparaisonAdapter {

    private final VersionsBudget versions;
    private final LectureProjet lecture;
    private final NomsDimensions dimensions;
    private final ExportListe export;

    public List<VersionBudgetaireOutput> listerVersions(Integer annee) {
        return versions.lister(lecture.lisible(annee));
    }

    public ComparaisonOutput comparerVersions(ComparerVersionsInput input) {
        Pageable page = CircuitReferentielBudgetaire.page(input.pageable(), Sort.unsorted());
        Comparaison c = comparer(input.annee(), input.de(), input.a());
        List<LigneComparee> retenues = input.modifiees() ? c.modifiees() : c.lignes();
        return new ComparaisonOutput(c.de(), c.a(), c.depenses(), c.recettes(), c.programmes(), c.structures(),
                c.sections(), c.modifiees().size(), CircuitReferentielBudgetaire.versPageRecord(new PageImpl<>(
                retenues.stream().skip(page.getOffset()).limit(page.getPageSize()).toList(), page, retenues.size())));
    }

    public FichierExport exporterComparaison(ExporterComparaisonInput input) {
        Comparaison c = comparer(input.annee(), input.de(), input.a());
        List<String> contexte = List.of("De : " + c.de().libelle(), "À : " + c.a().libelle(), export.edition());
        List<EcartVersions> ensemble = List.of(c.depenses(), c.recettes());
        return export.exporter("comparaison-budget-" + input.annee(), input.format(), List.of(
                ExportListe.tableau("Ensemble", contexte, regroupement(c), ensemble),
                ExportListe.tableau("Programmes", contexte, regroupement(c), c.programmes()),
                ExportListe.tableau("Structures", contexte, regroupement(c), c.structures()),
                ExportListe.tableau("Sections", contexte, regroupement(c), c.sections()),
                ExportListe.tableau("Lignes", contexte, List.of(
                        Colonne.texte("Référence", 24, LigneComparee::reference),
                        Colonne.texte("Libellé", 40, LigneComparee::libelle),
                        Colonne.texte("Structure", 24, LigneComparee::structure),
                        Colonne.montant(c.de().cle(), LigneComparee::avant), Colonne.montant(c.a().cle(), LigneComparee::apres),
                        Colonne.montant("Écart", LigneComparee::ecart),
                        Colonne.texte("Écart %", 10, l -> pourcentage(l.taux()))), c.lignes())));
    }

    private static List<Colonne<EcartVersions>> regroupement(Comparaison c) {
        return List.of(Colonne.texte("Code", 12, EcartVersions::code), Colonne.texte("Libellé", 40, EcartVersions::libelle),
                Colonne.montant(c.de().cle(), EcartVersions::avant), Colonne.montant(c.a().cle(), EcartVersions::apres),
                Colonne.montant("Écart", EcartVersions::ecart), Colonne.texte("Écart %", 10, e -> pourcentage(e.taux())));
    }

    private static String pourcentage(BigDecimal taux) {
        return taux == null ? null : taux.toPlainString().replace('.', ',') + " %";
    }

    private record Comparaison(VersionBudgetaireOutput de, VersionBudgetaireOutput a, EcartVersions depenses,
                               EcartVersions recettes, List<EcartVersions> programmes, List<EcartVersions> structures,
                               List<EcartVersions> sections, List<LigneComparee> lignes, List<LigneComparee> modifiees) {
    }

    /** Une ligne absente d'une version y vaut zéro. */
    private Comparaison comparer(Integer annee, String de, String a) {
        ExerciceBudgetaireEntity exercice = lecture.lisible(annee);
        VersionBudgetaireOutput premiere = versions.trouver(exercice, de);
        VersionBudgetaireOutput seconde = versions.trouver(exercice, a);
        Noms noms = dimensions.lire();
        Map<Combinaison, long[]> montants = new HashMap<>();
        versions.montants(exercice, de).forEach(m -> montants.computeIfAbsent(m.combinaison(), k -> new long[2])[0] = m.valeur());
        versions.montants(exercice, a).forEach(m -> montants.computeIfAbsent(m.combinaison(), k -> new long[2])[1] = m.valeur());
        List<LigneComparee> lignes = montants.entrySet().stream().map(e -> ligne(e.getKey(), e.getValue(), noms))
                .sorted(Comparator.comparing(LigneComparee::reference).thenComparing(LigneComparee::structure)).toList();
        Predicate<Combinaison> depense = c -> noms.depense(c.natureId());
        return new Comparaison(premiere, seconde, somme(null, "Dépenses", montants, depense),
                somme(null, "Recettes", montants, depense.negate()),
                regrouper(montants, depense, c -> noms.programme(c.elementId()).getCode(),
                        c -> noms.programme(c.elementId()).getLibelle()),
                regrouper(montants, depense, c -> noms.structure(c.structureId()), c -> noms.structure(c.structureId())),
                regrouper(montants, c -> true, c -> noms.nature(c.natureId()).getSection().name(),
                        c -> VoletBudget.libelle(noms.nature(c.natureId()).getSection())),
                lignes, lignes.stream().filter(l -> l.ecart() != 0).toList());
    }

    private static LigneComparee ligne(Combinaison c, long[] m, Noms noms) {
        return new LigneComparee(noms.reference(c.elementId(), c.natureId()), noms.libelle(c.elementId(), c.natureId()),
                noms.structure(c.structureId()), noms.nature(c.natureId()).getSens(), m[0], m[1], m[1] - m[0],
                Taux.precis(m[1] - m[0], m[0]));
    }

    private static List<EcartVersions> regrouper(Map<Combinaison, long[]> montants, Predicate<Combinaison> filtre,
                                                 Function<Combinaison, String> code, Function<Combinaison, String> libelle) {
        Map<String, Map<Combinaison, long[]>> groupes = new TreeMap<>();
        montants.forEach((c, m) -> {
            if (filtre.test(c)) {
                groupes.computeIfAbsent(code.apply(c), k -> new HashMap<>()).put(c, m);
            }
        });
        return groupes.entrySet().stream().map(e -> somme(e.getKey(), libelle.apply(e.getValue().keySet().iterator()
                .next()), e.getValue(), c -> true)).toList();
    }

    private static EcartVersions somme(String code, String libelle, Map<Combinaison, long[]> montants,
                                       Predicate<Combinaison> filtre) {
        long[] total = new long[2];
        montants.forEach((c, m) -> {
            if (filtre.test(c)) {
                total[0] += m[0];
                total[1] += m[1];
            }
        });
        return EcartVersions.de(code, libelle, total[0], total[1]);
    }
}
