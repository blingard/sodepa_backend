package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneEnCours;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.MembresGroupe;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.TableauExport;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.ProgrammesCampagne;
import com.sodepa.erp.budgetaire.projet.application.EtatProjet;
import com.sodepa.erp.budgetaire.projet.application.TypeProposition;
import com.sodepa.erp.budgetaire.projet.application.VoletBudget;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.LigneProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ListerLignesProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetDetailOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetDetailOutput.Arbitrage;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetDetailOutput.Origine;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput.TotalProjet;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetResumeOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.NomsDimensions.Noms;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ArbitrageEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.OrigineProjetEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PlafondEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetBudgetEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetLigneEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PropositionEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ArbitrageRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.OrigineProjetRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.PlafondRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetBudgetRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetLigneRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.PropositionRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;

/**
 * Projet de budget tel que l'écran et les exports le lisent.
 *
 * <p>
 * Il couvre toutes les structures : il se lit avec cette vue, au titre du
 * groupe de travail, ou comme chef de programme, qui défend le sien aux débats.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LectureProjet {

    private final ProjetBudgetRepository projetRepository;
    private final ProjetLigneRepository ligneRepository;
    private final PropositionRepository propositionRepository;
    private final PlafondRepository plafondRepository;
    private final OrigineProjetRepository origineRepository;
    private final ArbitrageRepository arbitrageRepository;
    private final NomsDimensions dimensions;
    private final ProgrammesCampagne programmes;
    private final CampagneEnCours enCours;
    private final MembresGroupe groupe;
    private final CircuitReferentielBudgetaire circuit;
    private final ExportListe export;
    private final UtilsService utilsService;

    public List<ProjetResumeOutput> listerProjets(Integer annee) {
        ExerciceBudgetaireEntity exercice = lisible(annee);
        List<ProjetBudgetEntity> projets = projetRepository.findByExerciceIdOrderByNumeroDesc(exercice.getId());
        NomsActeurs noms = circuit.noms(projets.stream().map(ProjetBudgetEntity::getConsolidePar));
        return projets.stream().map(p -> new ProjetResumeOutput(p.getNumero(), p.getEtat(), etat(p, exercice),
                noms.de(p.getConsolidePar()), p.getConsolideLe())).toList();
    }

    public ProjetBudgetOutput consulterProjet(ProjetInput input) {
        ExerciceBudgetaireEntity exercice = lisible(input.annee());
        return fiche(exercice, trouver(exercice, input.numero()));
    }

    public PageRecord<LigneProjetOutput> listerLignesProjet(ListerLignesProjetInput input) {
        ExerciceBudgetaireEntity exercice = lisible(input.annee());
        ProjetBudgetEntity projet = trouver(exercice, input.numero());
        String cherche = input.recherche() == null ? "" : input.recherche().strip().toLowerCase(Locale.FRENCH);
        Noms noms = dimensions.lire();
        List<ProjetLigneEntity> retenues = ligneRepository.findByProjetId(projet.getId()).stream()
                .filter(l -> input.structureId() == null || input.structureId().equals(l.getStructureId()))
                .filter(l -> input.programmeId() == null
                        || input.programmeId().equals(noms.programme(l.getElementId()).getId()))
                .filter(l -> input.section() == null || input.section() == noms.nature(l.getNatureId()).getSection())
                .filter(l -> !input.arbitrees() || l.getArbitre() != null)
                .filter(l -> (noms.reference(l.getElementId(), l.getNatureId()) + " "
                        + noms.libelle(l.getElementId(), l.getNatureId())).toLowerCase(Locale.FRENCH).contains(cherche))
                .sorted(ordre(noms)).toList();
        Pageable page = CircuitReferentielBudgetaire.page(input.pageable(), Sort.unsorted());
        List<ProjetLigneEntity> lues = retenues.stream().skip(page.getOffset()).limit(page.getPageSize()).toList();
        NomsActeurs acteurs = circuit.noms(lues.stream().map(ProjetLigneEntity::getArbitrePar).filter(Objects::nonNull));
        Predicate<ProjetLigneEntity> arbitrable = arbitrable(exercice, projet, noms);
        return CircuitReferentielBudgetaire.versPageRecord(new PageImpl<>(lues.stream()
                .map(l -> ligne(l, noms, acteurs, arbitrable.test(l))).toList(), page, retenues.size()));
    }

    public LigneProjetDetailOutput consulterLigneProjet(LigneProjetInput input) {
        ExerciceBudgetaireEntity exercice = lisible(input.annee());
        ProjetBudgetEntity projet = trouver(exercice, input.numero());
        return detail(exercice, projet, ligneDe(projet, input.ligneId()));
    }

    /** Synthèse, puis toutes les lignes, avec l'origine des écarts (US-BUD-510, US-BUD-511). */
    public FichierExport exporterProjet(ExporterProjetInput input) {
        ExerciceBudgetaireEntity exercice = lisible(input.annee());
        ProjetBudgetEntity projet = trouver(exercice, input.numero());
        ProjetBudgetOutput fiche = fiche(exercice, projet);
        Noms noms = dimensions.lire();
        List<String> contexte = List.of(fiche.etatLibelle(), "Dépenses " + fcfa(fiche.depenses()) + ", recettes "
                + fcfa(fiche.recettes()), export.edition());
        List<LigneProjetOutput> lignes = ligneRepository.findByProjetId(projet.getId()).stream().sorted(ordre(noms))
                .map(l -> ligne(l, noms, NomsActeurs.AUCUN, false)).toList();
        List<TableauExport> tableaux = new ArrayList<>();
        Map.of("Programmes", fiche.programmes(), "Structures", fiche.structures(), "Sections", fiche.sections())
                .entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> tableaux.add(ExportListe.tableau(e.getKey(), contexte, TOTAUX, e.getValue())));
        tableaux.add(ExportListe.tableau("Lignes", contexte, LIGNES, lignes));
        return export.exporter("projet-budget-" + exercice.getAnnee() + "-" + projet.getNumero(), input.format(),
                tableaux);
    }

    private static final List<Colonne<TotalProjet>> TOTAUX = List.of(Colonne.texte("Code", 12, TotalProjet::code),
            Colonne.texte("Libellé", 40, TotalProjet::libelle),
            Colonne.montant("Dépenses proposées", TotalProjet::depensesProposees),
            Colonne.montant("Dépenses en vigueur", TotalProjet::depenses),
            Colonne.montant("Plafond", TotalProjet::plafond), Colonne.montant("Dépassement", TotalProjet::depassement),
            Colonne.montant("Recettes", TotalProjet::recettes));

    private static final List<Colonne<LigneProjetOutput>> LIGNES = List.of(
            Colonne.texte("Référence", 24, LigneProjetOutput::reference),
            Colonne.texte("Libellé", 40, LigneProjetOutput::libelle),
            Colonne.texte("Structure", 24, LigneProjetOutput::structure),
            Colonne.texte("Source", 20, LigneProjetOutput::source),
            Colonne.montant("Proposé", LigneProjetOutput::propose), Colonne.montant("Arbitré", LigneProjetOutput::arbitre),
            Colonne.montant("Retenu", LigneProjetOutput::retenu),
            Colonne.texte("Commentaire", 40, LigneProjetOutput::commentaire));

    // ─── Partagé avec les actes ─────────────────────────────────────────────

    ExerciceBudgetaireEntity lisible(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.exercice(annee);
        if (!programmes.estChefDeProgramme()) {
            groupe.exigerVueDuProjet(exercice.getId());
        }
        return exercice;
    }

    ProjetBudgetEntity trouver(ExerciceBudgetaireEntity exercice, int numero) {
        return projetRepository.findByExerciceIdOrderByNumeroDesc(exercice.getId()).stream()
                .filter(p -> p.getNumero() == numero).findFirst().orElseThrow(LectureProjet::absent);
    }

    /** Verrouille le projet dans l'état attendu par l'acte. */
    @Transactional
    public ProjetBudgetEntity verrouiller(ExerciceBudgetaireEntity exercice, int numero, EtatProjet... attendus) {
        ProjetBudgetEntity projet = projetRepository.verrouiller(exercice.getId(), numero)
                .orElseThrow(LectureProjet::absent);
        if (!List.of(attendus).contains(projet.getEtat())) {
            throw new ConflitMetierException("PROJET_AUTRE_ETAT", "Le projet de budget n° " + numero + " est "
                    + projet.getEtat().libelle().toLowerCase(Locale.FRENCH) + " : rechargez-le.");
        }
        return projet;
    }

    ProjetLigneEntity ligneDe(ProjetBudgetEntity projet, UUID ligneId) {
        return ligneRepository.findById(ligneId).filter(l -> l.getProjetId().equals(projet.getId()))
                .orElseThrow(() -> new RessourceIntrouvableException("Cette ligne n'est pas dans le projet de budget."));
    }

    ProjetBudgetOutput fiche(ExerciceBudgetaireEntity exercice, ProjetBudgetEntity p) {
        Noms noms = dimensions.lire();
        List<ProjetLigneEntity> lignes = ligneRepository.findByProjetId(p.getId());
        Map<UUID, Long> plafonds = plafondRepository.findByExerciceId(exercice.getId()).stream().collect(Collectors
                .toMap(x -> x.getProgrammeId() == null ? x.getStructureId() : x.getProgrammeId(), PlafondEntity::getMontant));
        NomsActeurs acteurs = circuit.noms(Stream.of(p.getConsolidePar(), p.getArbitrePar(), p.getGroupePar(),
                p.getValidePar()).filter(Objects::nonNull));
        boolean ouverte = enCours.estOuverte(exercice);
        boolean service = utilsService.detientUnePermission(Permissions.CONSOLIDER_BUDGET_PROJET);
        boolean bureau = groupe.estAuBureau(exercice.getId());
        TotalProjet ensemble = total(null, null, null, lignes, noms, null);
        return new ProjetBudgetOutput(exercice.getAnnee(), p.getNumero(), p.getEtat(), etat(p, exercice),
                exercice.getEtat(), p.getManquants() == null ? List.of() : List.of(p.getManquants().split("\n")),
                p.getEtat().enDebat() ? recuesDepuis(p, noms) : List.of(), ensemble.depensesProposees(),
                ensemble.depenses(), ensemble.recettesProposees(), ensemble.recettes(), lignes.size(),
                (int) lignes.stream().filter(l -> l.getArbitre() != null).count(),
                totaux(lignes, l -> noms.programme(l.getElementId()).getId(), noms, plafonds,
                        id -> noms.element(id).getCode(), id -> noms.element(id).getLibelle()),
                totaux(lignes, ProjetLigneEntity::getStructureId, noms, plafonds, id -> null, noms::structure),
                sections(lignes, noms), acteurs.de(p.getConsolidePar()), p.getConsolideLe(),
                acteurs.de(p.getArbitrePar()), p.getArbitreLe(), acteurs.de(p.getGroupePar()), p.getGroupeLe(),
                p.getMotifRefus(), acteurs.de(p.getValidePar()), p.getValideLe(),
                ouverte && p.getEtat().enDebat() && (groupe.monRole(exercice.getId()).isPresent()
                        || programmes.estChefDeProgramme()), ouverte && service && p.getEtat().enDebat(),
                ouverte && p.getEtat().enDebat() && (service || bureau),
                ouverte && bureau && p.getEtat() == EtatProjet.CONSOLIDE,
                ouverte && bureau && p.getEtat() == EtatProjet.ARBITRE,
                ouverte && p.getEtat() == EtatProjet.VALIDE_GROUPE
                        && utilsService.detientUnePermission(Permissions.VALIDER_BUDGET_PROJET));
    }

    LigneProjetDetailOutput detail(ExerciceBudgetaireEntity exercice, ProjetBudgetEntity projet, ProjetLigneEntity l) {
        Noms noms = dimensions.lire();
        List<OrigineProjetEntity> origines = origineRepository.findByProjetLigneId(l.getId());
        Map<UUID, PropositionEntity> propositions = propositionRepository.findAllById(origines.stream()
                .map(OrigineProjetEntity::getPropositionId).toList()).stream()
                .collect(Collectors.toMap(PropositionEntity::getId, Function.identity()));
        List<ArbitrageEntity> arbitrages = arbitrageRepository.findByProjetLigneIdOrderByArbitreLe(l.getId());
        NomsActeurs acteurs = circuit.noms(arbitrages.stream().map(ArbitrageEntity::getArbitrePar));
        return new LigneProjetDetailOutput(ligne(l, noms, acteurs, arbitrable(exercice, projet, noms).test(l)),
                origines.stream().map(o -> new Origine(propositions.get(o.getPropositionId()).getType(),
                        nom(propositions.get(o.getPropositionId()), noms), o.getMontant(), o.getJustification())).toList(),
                arbitrages.stream().map(a -> new Arbitrage(a.getAvant(), a.getApres(), a.getCommentaire(),
                        acteurs.de(a.getArbitrePar()), a.getArbitreLe())).toList());
    }

    /** Le groupe arbitre toutes les lignes ; un chef de programme, celles de son programme (US-BUD-511). */
    Predicate<ProjetLigneEntity> arbitrable(ExerciceBudgetaireEntity exercice, ProjetBudgetEntity projet, Noms noms) {
        if (!projet.getEtat().enDebat() || !enCours.estOuverte(exercice)) {
            return l -> false;
        }
        boolean membre = groupe.monRole(exercice.getId()).isPresent();
        return l -> membre || programmes.estLeChef(noms.programme(l.getElementId()));
    }

    static String nom(PropositionEntity p, Noms noms) {
        return p.getType() == TypeProposition.PPA ? noms.element(p.getProgrammeId()).getCode() + " — "
                + noms.element(p.getProgrammeId()).getLibelle() : noms.structure(p.getStructureId());
    }

    // ─── Calculs ────────────────────────────────────────────────────────────

    /** Une fois validé en interne, le projet suit le budget jusqu'à la décision exécutoire (US-BUD-512). */
    private static String etat(ProjetBudgetEntity p, ExerciceBudgetaireEntity exercice) {
        if (p.getEtat() != EtatProjet.VALIDE_DG) {
            return p.getEtat().libelle();
        }
        return switch (exercice.getEtat()) {
            case APPROUVE_CA -> "Approuvé par le Conseil d'Administration";
            case EXECUTOIRE -> "Exécutoire";
            case CLOS -> "Clos";
            default -> p.getEtat().libelle();
        };
    }

    /** Ce que la consolidation ignore : transmis après elle, ou rendu à son auteur depuis. */
    private List<String> recuesDepuis(ProjetBudgetEntity p, Noms noms) {
        return propositionRepository.findByExerciceId(p.getExerciceId()).stream()
                .filter(x -> x.getCircuit().getSoumisLe() != null)
                .filter(x -> x.getCircuit().soumis() == x.getCircuit().getSoumisLe().isAfter(p.getConsolideLe()))
                .map(x -> nom(x, noms) + (x.getCircuit().soumis() ? "" : " (renvoyé)")).sorted().toList();
    }

    private static List<TotalProjet> totaux(List<ProjetLigneEntity> lignes, Function<ProjetLigneEntity, UUID> cle,
                                            Noms noms, Map<UUID, Long> plafonds,
                                            Function<UUID, String> codes, Function<UUID, String> libelles) {
        Map<UUID, List<ProjetLigneEntity>> parCle = lignes.stream().collect(Collectors.groupingBy(cle));
        return parCle.entrySet().stream().map(e -> total(e.getKey(), codes.apply(e.getKey()),
                libelles.apply(e.getKey()), e.getValue(), noms, plafonds.get(e.getKey())))
                .sorted(Comparator.comparing((TotalProjet t) -> Objects.toString(t.code(), ""))
                        .thenComparing(TotalProjet::libelle)).toList();
    }

    private static List<TotalProjet> sections(List<ProjetLigneEntity> lignes, Noms noms) {
        Map<SectionBudgetaire, List<ProjetLigneEntity>> parSection = lignes.stream()
                .collect(Collectors.groupingBy(l -> noms.nature(l.getNatureId()).getSection(), TreeMap::new,
                        Collectors.toList()));
        return parSection.entrySet().stream().map(e -> total(null, e.getKey().name(), VoletBudget.libelle(e.getKey()),
                e.getValue(), noms, null)).toList();
    }

    private static TotalProjet total(UUID id, String code, String libelle, List<ProjetLigneEntity> lignes, Noms noms,
                                     Long plafond) {
        long[] sommes = new long[4];
        for (ProjetLigneEntity l : lignes) {
            int rang = noms.depense(l.getNatureId()) ? 0 : 2;
            sommes[rang] += l.getPropose();
            sommes[rang + 1] += l.actuel();
        }
        return new TotalProjet(id, code, libelle, sommes[0], sommes[1], sommes[2], sommes[3], plafond,
                plafond == null ? 0 : Math.max(0, sommes[1] - plafond));
    }

    private static Comparator<ProjetLigneEntity> ordre(Noms noms) {
        return Comparator.comparing((ProjetLigneEntity l) -> noms.reference(l.getElementId(), l.getNatureId()))
                .thenComparing(l -> noms.structure(l.getStructureId()));
    }

    private static LigneProjetOutput ligne(ProjetLigneEntity l, Noms noms, NomsActeurs acteurs, boolean arbitrable) {
        NatureBudgetaireEntity nature = noms.nature(l.getNatureId());
        return new LigneProjetOutput(l.getId(), noms.reference(l.getElementId(), l.getNatureId()),
                noms.libelle(l.getElementId(), l.getNatureId()), noms.structure(l.getStructureId()),
                noms.programme(l.getElementId()).getCode(), nature.getSection(), nature.getSens(),
                noms.source(l.getSourceId()), l.getPropose(), l.getArbitre(), l.getRetenu(), l.getCommentaire(),
                acteurs.de(l.getArbitrePar()), l.getArbitreLe(), arbitrable);
    }

    private static RessourceIntrouvableException absent() {
        return new RessourceIntrouvableException("Ce projet de budget n'existe pas.");
    }
}
