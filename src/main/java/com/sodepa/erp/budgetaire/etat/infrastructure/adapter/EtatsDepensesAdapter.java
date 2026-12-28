package com.sodepa.erp.budgetaire.etat.infrastructure.adapter;

import com.sodepa.erp.budgetaire.anomalie.application.inputs.ListerAnomaliesInput;
import com.sodepa.erp.budgetaire.anomalie.application.outputs.AnomalieOutput;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.EtatAnomalie;
import com.sodepa.erp.budgetaire.commun.Periodes;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerBonsCommandeInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerEngagementsInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.BonCommandeOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.BonCommandeAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatBonCommande;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ListerLiquidationsInput;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerReallocationsInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.budgetaire.recette.application.inputs.ListerEncaissementsInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.EncaissementAdapter;
import com.sodepa.erp.budgetaire.visa.application.inputs.ListerVisasInput;
import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.commun.export.Colonne.instant;
import static com.sodepa.erp.budgetaire.commun.export.Colonne.jour;
import static com.sodepa.erp.budgetaire.commun.export.Colonne.montant;
import static com.sodepa.erp.budgetaire.commun.export.Colonne.texte;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Listes de l'exécution des dépenses en Excel et en PDF (CT-BUD-08) : visas,
 * bons d'engagement, bons de commande, liquidations et anomalies.
 *
 * <p>
 * Un export lit la liste que lit l'écran, page après page : il en a les
 * filtres, l'ordre, le périmètre et l'habilitation, et ne peut pas en montrer
 * davantage.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class EtatsDepensesAdapter {

    private static final List<Colonne<VisaOutput>> VISAS = List.of(
            texte("Numéro", 22, VisaOutput::numero),
            texte("Pièce", 16, VisaOutput::referencePiece),
            texte("Objet", 32, VisaOutput::objet),
            texte("Structure", 24, VisaOutput::structure),
            texte("Type de dépense", 18, VisaOutput::typeDepenseLibelle),
            montant("Montant", VisaOutput::montant),
            texte("Demandé par", 20, VisaOutput::demandeurNom),
            instant("Demandé le", VisaOutput::demandeLe),
            texte("Visé par", 20, VisaOutput::viseParNom),
            instant("Visé le", VisaOutput::viseLe),
            texte("État", 16, v -> libelle(v.etat())));

    private static final List<Colonne<EngagementOutput>> ENGAGEMENTS = List.of(
            texte("Numéro", 22, EngagementOutput::numero),
            texte("Objet", 30, EngagementOutput::objet),
            texte("Bénéficiaire", 24, EngagementOutput::beneficiaire),
            texte("Structure", 22, EngagementOutput::structure),
            texte("Type de dépense", 16, EngagementOutput::typeDepenseLibelle),
            montant("Engagé", EngagementOutput::montantNet),
            montant("Liquidé", EngagementOutput::montantLiquide),
            montant("Payé", EngagementOutput::montantPaye),
            texte("Établi par", 18, EngagementOutput::etabliParNom),
            instant("Établi le", EngagementOutput::etabliLe),
            instant("Signé le", EngagementOutput::signeLe),
            texte("État", 16, EngagementOutput::etatLibelle));

    private static final List<Colonne<BonCommandeOutput>> BONS_COMMANDE = List.of(
            texte("Numéro", 22, BonCommandeOutput::numero),
            texte("Bon d'engagement", 22, BonCommandeOutput::engagementNumero),
            texte("Objet", 30, BonCommandeOutput::objet),
            texte("Fournisseur", 24, BonCommandeOutput::beneficiaire),
            texte("Structure", 22, BonCommandeOutput::structure),
            montant("Montant", BonCommandeOutput::montant),
            jour("Signé le", BonCommandeOutput::signeLe),
            jour("Échéance", BonCommandeOutput::echeance),
            jour("Mis en demeure le", BonCommandeOutput::miseEnDemeureLe),
            texte("État", 16, c -> libelle(c.etat()) + (c.enRetard() ? ", en retard" : "")));

    private static final List<Colonne<LiquidationOutput>> LIQUIDATIONS = List.of(
            texte("Numéro", 22, LiquidationOutput::numero),
            texte("Facture", 18, LiquidationOutput::referenceFacture),
            jour("Date de la facture", LiquidationOutput::dateFacture),
            texte("Bon d'engagement", 22, LiquidationOutput::engagementNumero),
            texte("Bénéficiaire", 24, LiquidationOutput::beneficiaire),
            texte("Structure", 22, LiquidationOutput::structure),
            montant("Montant facturé", LiquidationOutput::montantFacture),
            montant("Liquidé", LiquidationOutput::montant),
            montant("Écart en attente", LiquidationOutput::montantEnAttente),
            texte("Liquidée par", 18, LiquidationOutput::prononceParNom),
            instant("Liquidée le", LiquidationOutput::prononceLe),
            texte("État", 12, l -> libelle(l.etat())));

    private static final List<Colonne<ReallocationOutput>> REALLOCATIONS = List.of(
            texte("Numéro", 22, ReallocationOutput::numero),
            texte("Objet", 30, ReallocationOutput::objet),
            texte("Ligne source", 26, r -> r.source().reference() + " — " + r.source().structure()),
            texte("Ligne bénéficiaire", 26, r -> r.cible().reference() + " — " + r.cible().structure()),
            montant("Montant", ReallocationOutput::montant),
            texte("Niveau", 7, r -> String.valueOf(r.niveau())),
            texte("Demandée par", 18, ReallocationOutput::demandeurNom),
            instant("Demandée le", ReallocationOutput::demandeLe),
            texte("Décision", 20, ReallocationOutput::decisionNumero),
            texte("Résolution du CA", 16, ReallocationOutput::resolutionReference),
            instant("Exécutée le", ReallocationOutput::executeeLe),
            texte("État", 18, ReallocationOutput::etatLibelle));

    private static final List<Colonne<EncaissementOutput>> ENCAISSEMENTS = List.of(
            texte("Référence", 18, EncaissementOutput::reference),
            Colonne.jour("Date", EncaissementOutput::dateEncaissement),
            texte("Lieu", 10, EncaissementOutput::lieuLibelle),
            texte("Payeur", 24, EncaissementOutput::payeur),
            texte("Structure", 24, EncaissementOutput::structure),
            texte("Nature", 24, EncaissementOutput::nature),
            montant("Montant", EncaissementOutput::montant),
            texte("Ligne", 24, EncaissementOutput::ligneReference),
            texte("État", 12, EncaissementOutput::etatLibelle),
            texte("Motif", 34, e -> e.motifAttente() == null ? e.motifAnnulation() : e.motifAttente()));

    private static final List<Colonne<AnomalieOutput>> ANOMALIES = List.of(
            texte("Anomalie", 26, AnomalieOutput::typeLibelle),
            texte("Référence", 20, AnomalieOutput::reference),
            texte("Explication", 50, AnomalieOutput::message),
            texte("Fois", 6, a -> String.valueOf(a.occurrences())),
            instant("Signalée le", AnomalieOutput::signaleeLe),
            texte("Traitée par", 20, AnomalieOutput::traiteeParNom),
            instant("Traitée le", AnomalieOutput::traiteeLe),
            texte("Régularisation", 34, AnomalieOutput::commentaire));

    private final VisaBudgetaireAdapter visas;
    private final EngagementAdapter engagements;
    private final BonCommandeAdapter bonsCommande;
    private final LiquidationAdapter liquidations;
    private final AnomalieAdapter anomalies;
    private final ConsultationReallocationAdapter reallocations;
    private final EncaissementAdapter encaissements;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final LignesDepense lignes;
    private final PerimetreBudgetaire perimetre;
    private final ExportListe export;
    private final UtilsService utilsService;

    @Transactional(readOnly = true)
    public FichierExport exporterVisas(ExporterListeInput<ListerVisasInput> input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_VISA_INFO);

        ListerVisasInput f = input.filtres();
        return export.exporter("visas", "Visas budgétaires", input.format(), VISAS, limitee(filtres(exercice(f.exerciceId()),
                        structure(f.structureId()), f.typeDepense() == null ? null : "type " + f.typeDepense().libelle(),
                        f.etat() == null ? null : "état " + libelle(f.etat()), f.plusDeJours() == null ? null
                                : "crédits mis de côté depuis plus de " + f.plusDeJours() + " jours", recherche(f.texte()))),
                page -> visas.lister(new ListerVisasInput(f.exerciceId(), f.structureId(), f.typeDepense(), f.etat(),
                        f.plusDeJours(), f.texte(), page)));
    }

    @Transactional(readOnly = true)
    public FichierExport exporterEngagements(ExporterListeInput<ListerEngagementsInput> input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        ListerEngagementsInput f = input.filtres();
        return export.exporter("bons-engagement", "Bons d'engagement", input.format(), ENGAGEMENTS,
                limitee(filtres(exercice(f.exerciceId()), structure(f.structureId()),
                        f.typeDepense() == null ? null : "type " + f.typeDepense().libelle(),
                        f.etat() == null ? null : "état " + f.etat().libelle(), recherche(f.texte()))),
                page -> engagements.lister(new ListerEngagementsInput(f.exerciceId(), f.structureId(), f.typeDepense(),
                        f.etat(), f.texte(), page)));
    }

    @Transactional(readOnly = true)
    public FichierExport exporterBonsCommande(ExporterListeInput<ListerBonsCommandeInput> input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        ListerBonsCommandeInput f = input.filtres();
        return export.exporter("bons-commande", "Bons de commande", input.format(), BONS_COMMANDE,
                limitee(filtres(f.etat() == null ? null : "état " + libelle(f.etat()))),
                page -> bonsCommande.lister(new ListerBonsCommandeInput(f.etat(), page)));
    }

    @Transactional(readOnly = true)
    public FichierExport exporterLiquidations(ExporterListeInput<ListerLiquidationsInput> input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_ENGAGEMENT_INFO);

        ListerLiquidationsInput f = input.filtres();
        return export.exporter("liquidations", "Factures et liquidations", input.format(), LIQUIDATIONS,
                limitee(filtres(f.etat() == null ? null : "état " + libelle(f.etat()),
                        f.engagementId() == null ? null : "un seul bon d'engagement", f.aPayer() ? "à payer" : null,
                        f.enAttente() ? "écart en attente" : null, recherche(f.texte()))),
                page -> liquidations.lister(new ListerLiquidationsInput(f.etat(), f.engagementId(), f.aPayer(),
                        f.enAttente(), f.texte(), page)));
    }

    /** Une anomalie n'a pas de structure : elle porte sur un échange entre modules, et la liste est entière. */
    @Transactional(readOnly = true)
    public FichierExport exporterAnomalies(ExporterListeInput<ListerAnomaliesInput> input) {
        utilsService.hasPermission(Permissions.TRAITER_BUDGET_ANOMALIE);

        ListerAnomaliesInput f = input.filtres();
        return export.exporter("anomalies", "Anomalies à régulariser", input.format(), ANOMALIES,
                List.of(f.etat() == EtatAnomalie.TRAITEE ? "Anomalies clôturées" : "Anomalies ouvertes"),
                page -> anomalies.lister(new ListerAnomaliesInput(f.etat(), page)));
    }

    @Transactional(readOnly = true)
    public FichierExport exporterReallocations(ExporterListeInput<ListerReallocationsInput> input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_REALLOCATION_INFO);

        ListerReallocationsInput f = input.filtres();
        return export.exporter("reallocations", "Réallocations de crédits", input.format(), REALLOCATIONS,
                limitee(filtres(exercice(f.exerciceId()), structure(f.structureId()),
                        f.niveau() == null ? null : "niveau " + f.niveau(),
                        f.etat() == null ? null : "état " + f.etat().libelle(), recherche(f.texte()))),
                page -> reallocations.lister(new ListerReallocationsInput(f.exerciceId(), f.structureId(), f.niveau(),
                        f.etat(), f.texte(), page)));
    }

    @Transactional(readOnly = true)
    public FichierExport exporterEncaissements(ExporterListeInput<ListerEncaissementsInput> input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_RECETTE_INFO);

        ListerEncaissementsInput f = input.filtres();
        return export.exporter("encaissements", "Encaissements", input.format(), ENCAISSEMENTS,
                limitee(filtres(f.annee() == null ? null : f.mois() == null ? "année " + f.annee()
                                : Periodes.libelle(Periodes.mois(f.annee(), f.mois())), structure(f.structureId()),
                        f.etat() == null ? null : "état " + f.etat().libelle(), recherche(f.texte()))),
                page -> encaissements.lister(new ListerEncaissementsInput(f.annee(), f.mois(), f.structureId(), f.etat(),
                        f.texte(), page)));
    }

    // ─── Filtres, écrits en clair : un export se lit loin de l'écran qui l'a produit ───

    private static List<String> filtres(String... choix) {
        List<String> poses = Stream.of(choix).filter(Objects::nonNull).toList();
        return List.of(poses.isEmpty() ? "Aucun filtre" : "Filtres : " + String.join(" · ", poses));
    }

    private List<String> limitee(List<String> contexte) {
        if (perimetre.courant().toutes()) {
            return contexte;
        }
        List<String> complet = new ArrayList<>(contexte);
        complet.add("Limité aux structures du périmètre de l'éditeur");
        return complet;
    }

    private String exercice(UUID id) {
        return id == null ? null : "exercice " + exerciceRepository.findById(id)
                .map(e -> String.valueOf(e.getAnnee())).orElse("inconnu");
    }

    private String structure(UUID id) {
        return id == null ? null : "structure " + lignes.structures(Set.of(id)).getOrDefault(id, "inconnue");
    }

    private static String recherche(String texte) {
        return texte == null || texte.isBlank() ? null : "recherche « " + texte.strip() + " »";
    }

    // ─── Libellés, ceux de l'écran ──────────────────────────────────────────

    private static String libelle(EtatVisa etat) {
        return switch (etat) {
            case A_VISER -> "À viser";
            case VISE -> "Crédit mis de côté";
            case CONSOMME -> "Engagé";
            case LIBERE -> "Crédit libéré";
            case REFUSE -> "Refusé";
            case ABANDONNE -> "Abandonné";
        };
    }

    private static String libelle(EtatBonCommande etat) {
        return switch (etat) {
            case TRANSMIS -> "Transmis";
            case EN_DEMEURE -> "En demeure";
            case EXECUTE -> "Livré";
            case ANNULE -> "Annulé";
        };
    }

    private static String libelle(EtatLiquidation etat) {
        return etat == EtatLiquidation.PROPOSEE ? "À liquider" : "Liquidée";
    }
}
