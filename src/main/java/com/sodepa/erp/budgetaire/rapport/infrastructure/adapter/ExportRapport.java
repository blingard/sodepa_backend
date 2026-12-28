package com.sodepa.erp.budgetaire.rapport.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ColonneExport;
import com.sodepa.erp.budgetaire.commun.export.ColonneExport.NatureColonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.commun.export.TableauExport;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartOutput;
import com.sodepa.erp.budgetaire.indicateur.application.outputs.IndicateurSuiviOutput;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.AlerteRapport;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.ElementRapport;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.ExecutionDepenses;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.LigneRapport;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.NombresExecution;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.ReallocationRapport;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.StructureRapport;
import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportDetailOutput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportOutput;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.EtatRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Rapport en Excel, une feuille par partie, ou en PDF, les parties à la suite (US-BUD-404). */
@Component
@RequiredArgsConstructor
public class ExportRapport {

    private static final String SANS_EXPLICATION = "Explication non fournie";
    private static final String NON_RENSEIGNE = "Non renseigné";

    private final ExportListe export;

    /** Ligne de la synthèse. */
    private record Mesure(String libelle, Long periode, Long cumul, BigDecimal taux, Long nombrePeriode, Long nombre) {
    }

    /** Un indicateur et l'élément qui le porte ; sans indicateur, l'élément seul. */
    private record Performance(ElementRapport element, IndicateurSuiviOutput indicateur) {
    }

    FichierExport produire(RapportDetailOutput detail, FormatExport format) {
        RapportOutput r = detail.rapport();
        ContenuRapport c = detail.contenu();
        List<TableauExport> tableaux = new ArrayList<>();
        List<String> contexte = new ArrayList<>();
        contexte.add(r.structure() == null ? "SODEPA, toutes structures" : r.structure());
        contexte.add(r.etat() == EtatRapport.REMIS ? "Remis par " + r.remisParNom()
                : "Provisoire : ce rapport n'est pas remis, ses chiffres peuvent encore changer.");
        contexte.add(export.edition());
        tableaux.add(ExportListe.tableau(r.typeLibelle() + " — " + r.periodeLibelle(), contexte, synthese(r), mesures(c)));
        if (r.type() == TypeRapport.TRIMESTRIEL) {
            tableaux.add(ExportListe.tableau("Performance des programmes", List.of(), PERFORMANCE, performances(c)));
            return export.exporter(nom(r), format, tableaux);
        }
        if (r.type() == TypeRapport.MENSUEL_SODEPA) {
            tableaux.add(ExportListe.tableau("Par structure", List.of(), STRUCTURES, c.structures()));
        }
        tableaux.add(ExportListe.tableau("Dépassements et économies", c.ecartsSansExplication() == 0 ? List.of()
                : List.of(c.ecartsSansExplication() + " écart(s) sans explication"), ECARTS, c.ecarts()));
        if (r.type() == TypeRapport.MENSUEL_SODEPA) {
            tableaux.add(ExportListe.tableau("Réallocations exécutées", List.of(), REALLOCATIONS, c.reallocations()));
            tableaux.add(ExportListe.tableau("Alertes de consommation", List.of(), ALERTES, c.alertes()));
        }
        tableaux.add(ExportListe.tableau("Lignes de dépenses", List.of(), DEPENSES,
                c.lignes().stream().filter(l -> l.depenses() != null).toList()));
        tableaux.add(ExportListe.tableau("Lignes de recettes", List.of(), RECETTES,
                c.lignes().stream().filter(l -> l.recettes() != null).toList()));
        return export.exporter(nom(r), format, tableaux);
    }

    private static String nom(RapportOutput r) {
        return "rapport-" + r.type().name().toLowerCase(Locale.ROOT).replace('_', '-') + "-" + r.annee()
                + (r.type().trimestriel() ? "-T" + r.periode() : String.format("-%02d", r.periode()));
    }

    private static List<Colonne<Mesure>> synthese(RapportOutput r) {
        String periode = r.type().trimestriel() ? "du trimestre" : "du mois";
        return List.of(Colonne.texte("Exécution", 30, Mesure::libelle),
                Colonne.montant("Montant " + periode, Mesure::periode),
                Colonne.montant("Cumul", Mesure::cumul), taux("Taux", Mesure::taux),
                Colonne.montant("Nombre " + periode, Mesure::nombrePeriode),
                Colonne.montant("Nombre en cumul", Mesure::nombre));
    }

    private static List<Mesure> mesures(ContenuRapport c) {
        ExecutionDepenses d = c.depenses();
        NombresExecution n = c.nombres();
        return List.of(new Mesure("Crédits ouverts", null, d.credit(), null, null, null),
                new Mesure("Engagements", d.engagePeriode(), d.engage(), d.tauxEngagement(), n.engagementsPeriode(),
                        n.engagements()),
                new Mesure("Liquidations", d.liquidePeriode(), d.liquide(), d.tauxExecution(), n.liquidationsPeriode(),
                        n.liquidations()),
                new Mesure("Paiements", d.payePeriode(), d.paye(), null, n.paiementsPeriode(), n.paiements()),
                new Mesure("Disponible", null, d.disponible(), null, null, null),
                new Mesure("Recettes prévues", null, c.recettes().prevision(), null, null, null),
                new Mesure("Recettes réalisées", c.recettes().duMois(), c.recettes().cumul(), c.recettes().taux(), null,
                        null));
    }

    private static <T> Colonne<T> taux(String libelle, Function<T, Object> valeur) {
        return new Colonne<>(new ColonneExport(libelle, NatureColonne.TAUX, 10), valeur);
    }

    private static final List<Colonne<StructureRapport>> STRUCTURES = List.of(
            Colonne.texte("Structure", 28, StructureRapport::structure),
            Colonne.montant("Crédit", s -> s.depenses().credit()),
            Colonne.montant("Engagé", s -> s.depenses().engage()),
            Colonne.montant("Liquidé", s -> s.depenses().liquide()),
            taux("Exécution", s -> s.depenses().tauxExecution()),
            Colonne.montant("Bons du mois", s -> s.nombres().engagementsPeriode()),
            Colonne.montant("Recettes", s -> s.recettes().cumul()),
            Colonne.texte("Écarts", 20, s -> s.ecartsSansExplication() == 0 ? s.ecarts() + " expliqué(s)"
                    : s.ecartsSansExplication() + " sur " + s.ecarts() + " sans explication"),
            Colonne.texte("Rapport", 12, s -> s.etatRapport() == EtatRapport.REMIS ? "Remis" : "Non remis"));

    private static final List<Colonne<EcartOutput>> ECARTS = List.of(
            Colonne.texte("Ligne", 24, EcartOutput::reference),
            Colonne.texte("Libellé", 30, EcartOutput::libelle),
            Colonne.texte("Structure", 20, EcartOutput::structure),
            Colonne.texte("Écart", 12, EcartOutput::natureLibelle),
            Colonne.montant("Attendu", EcartOutput::attendu),
            Colonne.montant("Consommé", EcartOutput::consomme),
            Colonne.montant("Différence", EcartOutput::montant),
            Colonne.texte("Cause", 40, e -> e.cause() == null ? SANS_EXPLICATION : e.cause()));

    private static final List<Colonne<ReallocationRapport>> REALLOCATIONS = List.of(
            Colonne.texte("Numéro", 18, ReallocationRapport::numero),
            Colonne.texte("Objet", 30, ReallocationRapport::objet),
            Colonne.texte("De", 34, ReallocationRapport::source),
            Colonne.texte("Vers", 34, ReallocationRapport::cible),
            Colonne.montant("Montant", ReallocationRapport::montant),
            Colonne.instant("Exécutée le", ReallocationRapport::executeeLe));

    private static final List<Colonne<AlerteRapport>> ALERTES = List.of(
            Colonne.texte("Ligne", 24, AlerteRapport::reference),
            Colonne.texte("Libellé", 34, AlerteRapport::libelle),
            Colonne.texte("Structure", 22, AlerteRapport::structure),
            Colonne.texte("Seuil franchi", 12, a -> a.seuil() + " %"),
            Colonne.texte("Taux d'alors", 12, a -> a.taux() + " %"),
            Colonne.instant("Le", AlerteRapport::signaleeLe));

    private static final List<Colonne<LigneRapport>> DEPENSES = List.of(
            Colonne.texte("Ligne", 24, LigneRapport::reference),
            Colonne.texte("Libellé", 30, LigneRapport::libelle),
            Colonne.texte("Structure", 20, LigneRapport::structure),
            Colonne.montant("Crédit", l -> l.depenses().credit()),
            Colonne.montant("Engagé du mois", l -> l.depenses().engagePeriode()),
            Colonne.montant("Engagé", l -> l.depenses().engage()),
            Colonne.montant("Liquidé", l -> l.depenses().liquide()),
            Colonne.montant("Payé", l -> l.depenses().paye()),
            Colonne.montant("Disponible", l -> l.depenses().disponible()),
            taux("Exécution", l -> l.depenses().tauxExecution()));

    private static final List<Colonne<LigneRapport>> RECETTES = List.of(
            Colonne.texte("Ligne", 24, LigneRapport::reference),
            Colonne.texte("Libellé", 34, LigneRapport::libelle),
            Colonne.texte("Structure", 22, LigneRapport::structure),
            Colonne.montant("Prévision", l -> l.recettes().prevision()),
            Colonne.montant("Réalisé du mois", l -> l.recettes().duMois()),
            Colonne.montant("Cumul", l -> l.recettes().cumul()),
            taux("Réalisation", l -> l.recettes().taux()));

    private static List<Performance> performances(ContenuRapport c) {
        List<Performance> performances = new ArrayList<>();
        for (ElementRapport e : c.elements()) {
            if (e.indicateurs().isEmpty()) {
                performances.add(new Performance(e, null));
            }
            e.indicateurs().forEach(i -> performances.add(new Performance(e, i)));
        }
        return performances;
    }

    private static final List<Colonne<Performance>> PERFORMANCE = List.of(
            Colonne.texte("Code", 14, p -> p.element().code()),
            Colonne.texte("Élément", 32, p -> p.element().libelle()),
            Colonne.montant("Crédit", p -> p.element().depenses().credit()),
            Colonne.montant("Liquidé", p -> p.element().depenses().liquide()),
            taux("Exécution", p -> p.element().depenses().tauxExecution()),
            Colonne.texte("Indicateur", 32, p -> p.indicateur() == null ? null : p.indicateur().indicateur()),
            Colonne.texte("Cible", 12, p -> p.indicateur() == null ? null
                    : mesure(p.indicateur().cible(), p.indicateur().unite())),
            Colonne.texte("Atteint", 14, p -> p.indicateur() == null ? null : p.indicateur().valeur() == null
                    ? NON_RENSEIGNE : mesure(p.indicateur().valeur(), p.indicateur().unite())),
            taux("Atteinte", p -> p.indicateur() == null ? null : p.indicateur().tauxAtteinte()));

    /** « 41 % », « 1200 doses ». */
    private static String mesure(BigDecimal valeur, String unite) {
        return valeur.stripTrailingZeros().toPlainString().replace('.', ',') + (unite == null ? "" : " " + unite);
    }
}
