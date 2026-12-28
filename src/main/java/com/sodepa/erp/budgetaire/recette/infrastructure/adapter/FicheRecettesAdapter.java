package com.sodepa.erp.budgetaire.recette.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.Periodes;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ColonneExport;
import com.sodepa.erp.budgetaire.commun.export.ColonneExport.NatureColonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour.Periode;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.Compteur;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.application.LigneSuivie;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.recette.application.inputs.FicheRecettesInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.FicheRecettesOutput;
import com.sodepa.erp.budgetaire.recette.application.outputs.FicheRecettesOutput.LigneRecettes;
import com.sodepa.erp.budgetaire.recette.application.outputs.FicheRecettesOutput.MontantsRecettes;
import com.sodepa.erp.budgetaire.recette.application.outputs.FicheRecettesOutput.NatureRecettes;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EncaissementEntity;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import com.sodepa.erp.budgetaire.recette.infrastructure.repo.EncaissementRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToLongFunction;

/**
 * Fiche mensuelle des recettes (US-BUD-402) : par nature et par unité, la
 * prévision, le réalisé du mois, le cumul depuis janvier et le taux.
 *
 * <p>
 * Le réalisé vient du journal des mouvements, daté du jour d'encaissement. Un
 * encaissement encore « à imputer » n'y est donc pas : la fiche en donne le
 * nombre et le montant, pour qu'un réalisé faible ne trompe personne.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FicheRecettesAdapter {

    private static final List<Colonne<Rangee>> COLONNES = List.of(
            Colonne.texte("Nature", 28, Rangee::nature),
            Colonne.texte("Structure", 26, Rangee::structure),
            Colonne.texte("Ligne", 24, Rangee::reference),
            Colonne.montant("Prévision", r -> r.montants().prevision()),
            Colonne.montant("Réalisé du mois", r -> r.montants().duMois()),
            Colonne.montant("Cumul", r -> r.montants().cumul()),
            new Colonne<>(new ColonneExport("Taux de réalisation", NatureColonne.TAUX, 12), r -> r.montants().taux()),
            Colonne.texte("Observation", 22, r -> r.montants().auDelaDesPrevisions() ? "Au-delà des prévisions" : null));

    private final LigneBudgetaireRepository ligneRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final EncaissementRepository encaissementRepository;
    private final CompteursAuJour compteurs;
    private final LignesDepense lignes;
    private final PerimetreBudgetaire perimetre;
    private final ExportListe export;
    private final UtilsService utilsService;

    /** Ligne du fichier : une nature, une de ses lignes, ou le total. */
    private record Rangee(String nature, String structure, String reference, MontantsRecettes montants) {
    }

    public FicheRecettesOutput consulterFiche(FicheRecettesInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RECETTE_INFO);

        YearMonth mois = Periodes.mois(input.annee(), input.mois());
        ExerciceBudgetaireEntity exercice = exerciceRepository.findByAnnee(input.annee())
                .orElseThrow(() -> new RessourceIntrouvableException("L'exercice " + input.annee() + " n'existe pas."));
        Perimetre visible = perimetre.courant();
        Map<UUID, Periode> periodes = compteurs.lire(exercice.getId(), mois.atDay(1), mois.atEndOfMonth());

        Map<UUID, LigneSuivie> natures = new LinkedHashMap<>();
        Map<UUID, List<LigneRecettes>> parNature = new HashMap<>();
        List<LigneRecettes> toutes = new ArrayList<>();
        ligneRepository.suivies(exercice.getId(), input.structureId(), SensBudgetaire.RECETTE, visible.toutes(),
                visible.pourRequete()).stream().sorted(Comparator.comparing(LigneSuivie::natureCode)
                .thenComparing(LigneSuivie::structure)).forEach(l -> {
            Periode p = periodes.getOrDefault(l.id(), Periode.VIDE);
            LigneRecettes ligne = new LigneRecettes(l.id(), l.reference(), l.elementLibelle(), l.natureLibelle(),
                    l.structureId(), l.structure(), MontantsRecettes.de(l.creditInitial(),
                    p.variation(Compteur.REALISE), p.solde(Compteur.REALISE)));
            natures.putIfAbsent(l.natureId(), l);
            parNature.computeIfAbsent(l.natureId(), id -> new ArrayList<>()).add(ligne);
            toutes.add(ligne);
        });

        List<EncaissementEntity> aImputer = encaissementRepository.findByEtatInAndDateEncaissementBetweenOrderByDateEncaissement(
                        EnumSet.of(EtatEncaissement.A_IMPUTER), mois.atDay(1), mois.atEndOfMonth()).stream()
                .filter(e -> visible.couvre(e.getStructureId()))
                .filter(e -> input.structureId() == null || input.structureId().equals(e.getStructureId())).toList();
        return new FicheRecettesOutput(input.annee(), input.mois(), Periodes.libelle(mois), visible.toutes(),
                total(toutes), natures.values().stream().map(n -> new NatureRecettes(n.natureId(), n.natureCode(),
                        n.natureLibelle(), total(parNature.get(n.natureId())))).toList(), toutes, aImputer.size(),
                aImputer.stream().mapToLong(EncaissementEntity::getMontant).sum());
    }

    public FichierExport exporterFiche(ExporterListeInput<FicheRecettesInput> input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RECETTE_INFO);

        FicheRecettesOutput fiche = consulterFiche(input.filtres());
        List<Rangee> rangees = new ArrayList<>();
        for (NatureRecettes n : fiche.parNature()) {
            fiche.lignes().stream().filter(l -> l.nature().equals(n.libelle()) && l.reference().endsWith(n.code()))
                    .forEach(l -> rangees.add(new Rangee(l.nature(), l.structure(), l.reference(), l.montants())));
            rangees.add(new Rangee("Total " + n.libelle(), null, null, n.montants()));
        }
        rangees.add(new Rangee("TOTAL DES RECETTES", null, null, fiche.total()));
        List<String> contexte = new ArrayList<>();
        contexte.add("Mois : " + fiche.periode());
        if (input.filtres().structureId() != null) {
            contexte.add("Structure : " + lignes.structures(Set.of(input.filtres().structureId()))
                    .get(input.filtres().structureId()));
        } else if (!fiche.perimetreGlobal()) {
            contexte.add("Limité aux structures du périmètre de l'éditeur");
        }
        if (fiche.nombreAImputer() > 0) {
            contexte.add(fiche.nombreAImputer() + " encaissement(s) du mois à imputer, non compris : "
                    + SaisieDepense.fcfa(fiche.montantAImputer()));
        }
        return export.exporter("fiche-recettes-" + YearMonth.of(fiche.annee(), fiche.mois()),
                "Fiche de suivi des recettes — " + fiche.periode(), input.format(), COLONNES, contexte, rangees);
    }

    private static MontantsRecettes total(List<LigneRecettes> lignes) {
        return MontantsRecettes.de(somme(lignes, MontantsRecettes::prevision), somme(lignes, MontantsRecettes::duMois),
                somme(lignes, MontantsRecettes::cumul));
    }

    private static long somme(List<LigneRecettes> lignes, ToLongFunction<MontantsRecettes> montant) {
        return lignes.stream().map(LigneRecettes::montants).mapToLong(montant).sum();
    }
}
