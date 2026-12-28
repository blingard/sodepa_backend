package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ObjetPiece;
import com.sodepa.erp.budgetaire.campagne.application.outputs.PieceCampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.PiecesCampagne;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.commun.export.TableauExport;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.projet.application.EtatProjet;
import com.sodepa.erp.budgetaire.projet.application.PartieAnnexe;
import com.sodepa.erp.budgetaire.projet.application.TypeAnnexe;
import com.sodepa.erp.budgetaire.projet.application.inputs.AnnexeInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.CompleterAnnexeInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.AnnexesOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.AnnexesOutput.PlanAnnexe;
import com.sodepa.erp.budgetaire.projet.application.outputs.AnnexesOutput.PosteAnnexe;
import com.sodepa.erp.budgetaire.projet.application.outputs.AnnexesOutput.RangeePlan;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.NomsDimensions.Noms;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.VersionsBudget.Montant;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.AnnexeEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetBudgetEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.RangeeAnnexe;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.AnnexeRepository;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.creation.FichierEnMemoire;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Annexes du projet de budget (US-BUD-514, [PB] § 4.2, étape 20).
 *
 * <p>
 * Exploitation, investissement et opérations en capital se lisent dans les
 * lignes. La trésorerie et le financement demandent ce que le budget ne dit
 * pas (rythme des encaissements, emprunts) : l'ERP en propose une base, que le
 * Service du Budget complète puis joint.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AnnexeAdapter {

    private static final int MOIS = 12;
    private static final List<String> NOMS_DES_MOIS = List.of("Janv.", "Févr.", "Mars", "Avril", "Mai", "Juin", "Juil.",
            "Août", "Sept.", "Oct.", "Nov.", "Déc.");

    private final AnnexeRepository annexeRepository;
    private final LectureProjet lecture;
    private final VersionsBudget versions;
    private final NomsDimensions dimensions;
    private final PiecesCampagne pieces;
    private final ExportListe export;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional(readOnly = true)
    public AnnexesOutput consulterAnnexes(ProjetInput input) {
        ExerciceBudgetaireEntity exercice = lecture.lisible(input.annee());
        return annexes(exercice, lecture.trouver(exercice, input.numero()));
    }

    /** Un plan joint puis corrigé est à joindre de nouveau. */
    @Transactional
    public AnnexesOutput completerAnnexe(CompleterAnnexeInput input) {
        ExerciceBudgetaireEntity exercice = lecture.lisible(input.annee());
        ProjetBudgetEntity projet = aCompleter(exercice, input.numero());
        List<RangeeAnnexe> rangees = input.rangees().stream().map(r -> rangee(r, input.type())).toList();
        if (rangees.isEmpty()) {
            throw new RequeteInvalideException("PLAN_VIDE", "Un plan a au moins une rangée.");
        }
        AnnexeEntity annexe = annexeRepository.findByProjetIdAndType(projet.getId(), input.type())
                .orElseGet(() -> AnnexeEntity.builder().id(UUID.randomUUID()).projetId(projet.getId())
                        .type(input.type()).build());
        annexe.getRangees().clear();
        annexe.getRangees().addAll(rangees);
        annexe.setJointPar(null);
        annexe.setJointLe(null);
        annexeRepository.saveAndFlush(annexe);
        return annexes(exercice, projet);
    }

    @Transactional
    public AnnexesOutput joindreAnnexe(AnnexeInput input) {
        ExerciceBudgetaireEntity exercice = lecture.lisible(input.annee());
        ProjetBudgetEntity projet = aCompleter(exercice, input.numero());
        AnnexeEntity annexe = annexeRepository.findByProjetIdAndType(projet.getId(), input.type())
                .orElseThrow(() -> new ConflitMetierException("PLAN_A_COMPLETER",
                        "Complétez et enregistrez d'abord ce plan : l'ERP n'en propose qu'une base."));
        if (annexe.getJointLe() != null) {
            throw new ConflitMetierException("PLAN_DEJA_JOINT", "Ce plan est déjà joint au budget.");
        }
        String nom = input.type() == TypeAnnexe.TRESORERIE ? "plan-tresorerie-" : "plan-financement-";
        FichierExport pdf = export.exporter(nom + exercice.getAnnee(), FormatExport.PDF,
                List.of(tableau(plan(annexe, List.of(), null), exercice)));
        pieces.deposer(exercice.getId(), ObjetPiece.ANNEXE, annexe.getId(), new FichierEnMemoire("document",
                pdf.nomFichier(), pdf.typeMime(), pdf.contenu()), input.type().libelle() + " du budget "
                + exercice.getAnnee());
        annexe.setJointPar(utilsService.getCurrentUserData().userId());
        annexe.setJointLe(horloge.instant());
        annexeRepository.saveAndFlush(annexe);
        return annexes(exercice, projet);
    }

    @Transactional(readOnly = true)
    public FichierExport exporterAnnexes(ExporterProjetInput input) {
        ExerciceBudgetaireEntity exercice = lecture.lisible(input.annee());
        AnnexesOutput a = annexes(exercice, lecture.trouver(exercice, input.numero()));
        List<String> contexte = contexte(exercice);
        List<Colonne<PosteAnnexe>> postes = List.of(
                Colonne.texte("Partie", 12, p -> p.partie() == PartieAnnexe.RESSOURCES ? "Ressources" : "Emplois"),
                Colonne.texte("Code", 12, PosteAnnexe::code), Colonne.texte("Libellé", 50, PosteAnnexe::libelle),
                Colonne.montant("Montant", PosteAnnexe::montant));
        List<TableauExport> tableaux = new ArrayList<>(List.of(
                ExportListe.tableau("Exploitation", contexte, postes, a.exploitation()),
                ExportListe.tableau("Investissement", contexte, postes, a.investissement()),
                ExportListe.tableau("Opérations en capital", contexte, postes, a.capital())));
        a.plans().forEach(p -> tableaux.add(tableau(p, exercice)));
        return export.exporter("annexes-budget-" + exercice.getAnnee(), input.format(), tableaux);
    }

    // ─── Calcul ─────────────────────────────────────────────────────────────

    private AnnexesOutput annexes(ExerciceBudgetaireEntity exercice, ProjetBudgetEntity projet) {
        Noms noms = dimensions.lire();
        List<Montant> montants = versions.enVigueur(exercice, projet);
        List<Montant> investissements = deLaSection(montants, noms, SectionBudgetaire.INVESTISSEMENT);
        Map<TypeAnnexe, AnnexeEntity> saisies = new EnumMap<>(TypeAnnexe.class);
        List.of(TypeAnnexe.values()).forEach(t -> annexeRepository.findByProjetIdAndType(projet.getId(), t)
                .ifPresent(x -> saisies.put(t, x)));
        Map<UUID, List<PieceCampagneOutput>> jointes = pieces.parObjet(saisies.values().stream()
                .map(AnnexeEntity::getId).toList());
        NomsActeurs acteurs = circuit.noms(saisies.values().stream().map(AnnexeEntity::getJointPar)
                .filter(Objects::nonNull));
        return new AnnexesOutput(exercice.getAnnee(), projet.getNumero(), Stream.concat(
                postes(PartieAnnexe.RESSOURCES, deLaSection(montants, noms, SectionBudgetaire.PRODUITS), noms),
                postes(PartieAnnexe.EMPLOIS, deLaSection(montants, noms, SectionBudgetaire.FONCTIONNEMENT), noms)).toList(),
                parStructure(investissements, noms), Stream.concat(parSource(investissements, noms),
                postes(PartieAnnexe.EMPLOIS, investissements, noms)).toList(),
                Stream.of(TypeAnnexe.values()).map(t -> saisies.containsKey(t)
                        ? plan(saisies.get(t), jointes.getOrDefault(saisies.get(t).getId(), List.of()), acteurs)
                        : propose(t, montants, noms)).toList(), completable(exercice, projet));
    }

    private static List<Montant> deLaSection(List<Montant> montants, Noms noms, SectionBudgetaire section) {
        return montants.stream().filter(m -> noms.nature(m.combinaison().natureId()).getSection() == section).toList();
    }

    private static Stream<PosteAnnexe> postes(PartieAnnexe partie, List<Montant> montants, Noms noms) {
        return montants.stream().collect(Collectors.groupingBy(m -> noms.nature(m.combinaison().natureId()).getCode(),
                TreeMap::new, Collectors.toList())).entrySet().stream().map(e -> new PosteAnnexe(partie, e.getKey(),
                noms.nature(e.getValue().getFirst().combinaison().natureId()).getLibelle(), somme(e.getValue())));
    }

    private static List<PosteAnnexe> parStructure(List<Montant> montants, Noms noms) {
        return montants.stream().map(m -> new PosteAnnexe(PartieAnnexe.EMPLOIS, noms.reference(m.combinaison()
                .elementId(), m.combinaison().natureId()), noms.libelle(m.combinaison().elementId(),
                m.combinaison().natureId()) + ", " + noms.structure(m.combinaison().structureId()), m.valeur()))
                .sorted(Comparator.comparing(PosteAnnexe::code).thenComparing(PosteAnnexe::libelle)).toList();
    }

    private static Stream<PosteAnnexe> parSource(List<Montant> montants, Noms noms) {
        return montants.stream().filter(m -> m.sourceId() != null).collect(Collectors.groupingBy(Montant::sourceId))
                .entrySet().stream().map(e -> new PosteAnnexe(PartieAnnexe.RESSOURCES,
                        noms.sources().get(e.getKey()).getCode(), noms.sources().get(e.getKey()).getLibelle(),
                        somme(e.getValue()))).sorted(Comparator.comparing(PosteAnnexe::code));
    }

    private static long somme(List<Montant> montants) {
        return montants.stream().mapToLong(Montant::valeur).sum();
    }

    /** Base de départ : un douzième par mois ; ou l'autofinancement et les sources des investissements. */
    private static PlanAnnexe propose(TypeAnnexe type, List<Montant> montants, Noms noms) {
        List<RangeePlan> rangees = new ArrayList<>();
        List<Montant> investissements = deLaSection(montants, noms, SectionBudgetaire.INVESTISSEMENT);
        List<Montant> produits = deLaSection(montants, noms, SectionBudgetaire.PRODUITS);
        List<Montant> charges = deLaSection(montants, noms, SectionBudgetaire.FONCTIONNEMENT);
        if (type == TypeAnnexe.TRESORERIE) {
            rangees.add(new RangeePlan(PartieAnnexe.RESSOURCES, "Trésorerie en début d'année",
                    Collections.nCopies(MOIS, 0L)));
            Stream.of(postes(PartieAnnexe.RESSOURCES, produits, noms), postes(PartieAnnexe.EMPLOIS, charges, noms),
                    postes(PartieAnnexe.EMPLOIS, investissements, noms)).flatMap(Function.identity()).forEach(p ->
                    rangees.add(new RangeePlan(p.partie(), p.code() + " — " + p.libelle(), parMois(p.montant()))));
        } else {
            rangees.add(annuelle(PartieAnnexe.RESSOURCES, "Capacité d'autofinancement",
                    Math.max(0, somme(produits) - somme(charges))));
            parSource(investissements.stream().filter(m -> m.sourceId() != null && noms.sources().get(m.sourceId())
                    .getType() != TypeSourceFinancement.RESSOURCES_PROPRES).toList(), noms)
                    .forEach(p -> rangees.add(annuelle(p.partie(), p.libelle(), p.montant())));
            rangees.add(annuelle(PartieAnnexe.RESSOURCES, "Emprunts", 0));
            postes(PartieAnnexe.EMPLOIS, investissements, noms)
                    .forEach(p -> rangees.add(annuelle(p.partie(), p.libelle(), p.montant())));
            rangees.add(annuelle(PartieAnnexe.EMPLOIS, "Remboursement des emprunts", 0));
            rangees.add(annuelle(PartieAnnexe.EMPLOIS, "Variation du besoin en fonds de roulement", 0));
        }
        return new PlanAnnexe(type, type.libelle(), true, rangees, solde(type, rangees), null, null, List.of());
    }

    private static RangeePlan annuelle(PartieAnnexe partie, String libelle, long montant) {
        return new RangeePlan(partie, libelle, List.of(montant));
    }

    /** Le reste de la division va à décembre : les mois redonnent le montant voté. */
    private static List<Long> parMois(long montant) {
        List<Long> mois = new ArrayList<>(Collections.nCopies(MOIS, montant / MOIS));
        mois.set(MOIS - 1, montant - montant / MOIS * (MOIS - 1));
        return mois;
    }

    private static PlanAnnexe plan(AnnexeEntity a, List<PieceCampagneOutput> jointes, NomsActeurs acteurs) {
        List<RangeePlan> rangees = a.getRangees().stream()
                .map(r -> new RangeePlan(r.getPartie(), r.getLibelle(), r.valeurs())).toList();
        return new PlanAnnexe(a.getType(), a.getType().libelle(), false, rangees, solde(a.getType(), rangees),
                acteurs == null ? null : acteurs.de(a.getJointPar()), a.getJointLe(), jointes);
    }

    private static List<Long> solde(TypeAnnexe type, List<RangeePlan> rangees) {
        List<Long> soldes = new ArrayList<>();
        long cumul = 0;
        for (int i = 0; i < type.colonnes(); i++) {
            for (RangeePlan r : rangees) {
                cumul += r.partie() == PartieAnnexe.RESSOURCES ? r.montants().get(i) : -r.montants().get(i);
            }
            soldes.add(cumul);
        }
        return soldes;
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    /** Les plans se préparent sur le budget validé en interne, avant qu'il ne parte au Conseil d'Administration. */
    private boolean completable(ExerciceBudgetaireEntity exercice, ProjetBudgetEntity projet) {
        return projet.getEtat() == EtatProjet.VALIDE_DG && exercice.getEtat() == EtatExercice.EN_PREPARATION
                && utilsService.detientUnePermission(Permissions.CONSOLIDER_BUDGET_PROJET);
    }

    private ProjetBudgetEntity aCompleter(ExerciceBudgetaireEntity exercice, int numero) {
        utilsService.hasPermission(Permissions.CONSOLIDER_BUDGET_PROJET);
        ProjetBudgetEntity projet = lecture.trouver(exercice, numero);
        if (!completable(exercice, projet)) {
            throw new ConflitMetierException("ANNEXES_FERMEES", "Les plans se complètent entre la validation interne du "
                    + "projet de budget et son approbation par le Conseil d'Administration.");
        }
        return projet;
    }

    private static RangeeAnnexe rangee(CompleterAnnexeInput.RangeeSaisie r, TypeAnnexe type) {
        String libelle = texte(r.libelle(), 255, "LIBELLE_OBLIGATOIRE", "Donnez un libellé à chaque rangée.");
        if (r.partie() == null || r.montants() == null || r.montants().size() != type.colonnes()
                || r.montants().stream().anyMatch(m -> m == null || m < 0 || m > LigneBudgetaireAdapter.CREDIT_MAX)) {
            throw new RequeteInvalideException("RANGEE_INVALIDE", "La rangée « " + libelle + " » attend "
                    + type.colonnes() + " montant(s) en FCFA, positifs ou nuls.");
        }
        return RangeeAnnexe.de(r.partie(), libelle, r.montants());
    }

    // ─── Fichiers ───────────────────────────────────────────────────────────

    private List<String> contexte(ExerciceBudgetaireEntity exercice) {
        return List.of("Budget " + exercice.getAnnee(), "Montants en FCFA", export.edition());
    }

    private TableauExport tableau(PlanAnnexe plan, ExerciceBudgetaireEntity exercice) {
        List<Colonne<RangeePlan>> colonnes = new ArrayList<>(List.of(Colonne.texte("Partie", 12, r -> r.partie() == null
                ? "Solde" : r.partie() == PartieAnnexe.RESSOURCES ? "Ressources" : "Emplois"),
                Colonne.texte("Libellé", 36, RangeePlan::libelle)));
        for (int i = 0; i < plan.type().colonnes(); i++) {
            int rang = i;
            colonnes.add(Colonne.montant(plan.type().colonnes() == 1 ? "Montant" : NOMS_DES_MOIS.get(i),
                    r -> r.montants().get(rang)));
        }
        List<RangeePlan> rangees = new ArrayList<>(plan.rangees());
        rangees.add(new RangeePlan(null, plan.type() == TypeAnnexe.TRESORERIE ? "Trésorerie en fin de mois"
                : "Ressources moins emplois", plan.solde()));
        return ExportListe.tableau(plan.libelle(), contexte(exercice), colonnes, rangees);
    }
}
