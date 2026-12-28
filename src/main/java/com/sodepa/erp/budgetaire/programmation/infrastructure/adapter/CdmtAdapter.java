package com.sodepa.erp.budgetaire.programmation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneEnCours;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.DestinatairesCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.MembresGroupe;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;
import com.sodepa.erp.budgetaire.programmation.application.inputs.DossierProgrammeInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ExporterCampagneInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RenvoyerDossierInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ReviserCdmtInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.CdmtOutput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.CdmtOutput.ActiviteCdmt;
import com.sodepa.erp.budgetaire.programmation.application.outputs.CdmtOutput.IndicateurTriennal;
import com.sodepa.erp.budgetaire.programmation.application.outputs.ProgrammationOutput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.ProgrammationOutput.ProgrammeSuivi;
import com.sodepa.erp.budgetaire.programmation.application.outputs.ProgrammeOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CdmtEntity;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CircuitDossier;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.IndicateurCdmt;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.MontantCdmt;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.PerformanceEntity;
import com.sodepa.erp.budgetaire.programmation.infrastructure.repo.CdmtRepository;
import com.sodepa.erp.budgetaire.programmation.infrastructure.repo.PerformanceRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * CDMT des programmes : révision par le chef de programme, validation par le
 * groupe de travail, consolidation (US-BUD-505, US-BUD-510).
 *
 * <p>
 * Un CDMT glisse d'un an à chaque campagne : les deux années qu'il partage avec
 * le précédent sont reprises, la troisième reste à saisir.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class CdmtAdapter {

    private static final int ANNEES = 3;
    private static final String OBJET = "Le CDMT";

    private final CdmtRepository cdmtRepository;
    private final PerformanceRepository performanceRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final CampagneEnCours enCours;
    private final ProgrammesCampagne programmes;
    private final AvancementProgrammation avancement;
    private final MembresGroupe groupe;
    private final DestinatairesCampagne destinataires;
    private final ExportListe export;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Contenu d'un CDMT, enregistré ou proposé d'après le précédent. */
    private record Contenu(Map<UUID, Long[]> montants, Map<UUID, List<IndicateurTriennal>> indicateurs,
                           Integer reprisDe) {
    }

    @Transactional(readOnly = true)
    public CdmtOutput consulterCdmt(DossierProgrammeInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        return fiche(enCours.exercice(input.annee()), programmes.programme(input.programmeId()));
    }

    /** Enregistre un brouillon : un montant ou une cible peut encore manquer. */
    @Transactional
    public CdmtOutput reviserCdmt(ReviserCdmtInput input) {
        utilsService.hasPermission(Permissions.PROGRAMMER_BUDGET);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        ElementProgrammatiqueEntity programme = programmes.programme(input.programmeId());
        programmes.exigerChef(programme);
        CdmtEntity cdmt = cdmtRepository.findByExerciceIdAndProgrammeId(exercice.getId(), programme.getId())
                .orElseGet(() -> CdmtEntity.builder().id(UUID.randomUUID()).exerciceId(exercice.getId())
                        .programmeId(programme.getId()).build());
        cdmt.getCircuit().exigerBrouillon(OBJET);
        Set<UUID> connues = programmes.nomenclature().activites(programme.getId()).stream()
                .map(ElementProgrammatiqueEntity::getId).collect(Collectors.toSet());
        List<MontantCdmt> montants = new ArrayList<>();
        List<IndicateurCdmt> indicateurs = new ArrayList<>();
        Set<UUID> vues = new HashSet<>();
        for (ReviserCdmtInput.ActiviteCdmtSaisie a : input.activites() == null ? List.<ReviserCdmtInput.ActiviteCdmtSaisie>of()
                : input.activites()) {
            if (!connues.contains(a.activiteId()) || !vues.add(a.activiteId())) {
                throw new RequeteInvalideException("ACTIVITE_INCONNUE",
                        "Une activité n'est pas dans le programme " + programme.getCode() + ", ou y figure deux fois.");
            }
            for (int i = 0; i < ANNEES; i++) {
                Long montant = rang(a.montants(), i);
                if (montant != null && (montant < 0 || montant > LigneBudgetaireAdapter.CREDIT_MAX)) {
                    throw new RequeteInvalideException("MONTANT_INVALIDE",
                            "Un montant ne peut pas être négatif ni dépasser mille milliards de FCFA.");
                }
                if (montant != null) {
                    montants.add(new MontantCdmt(a.activiteId(), exercice.getAnnee() + i, montant));
                }
            }
            for (ReviserCdmtInput.IndicateurTriennalSaisi ind : a.indicateurs() == null ? List.<ReviserCdmtInput.IndicateurTriennalSaisi>of()
                    : a.indicateurs()) {
                indicateurs.add(new IndicateurCdmt(a.activiteId(), libelleIndicateur(ind.libelle()),
                        uniteIndicateur(ind.unite()), cible(rang(ind.cibles(), 0)), cible(rang(ind.cibles(), 1)),
                        cible(rang(ind.cibles(), 2))));
            }
        }
        cdmt.getMontants().clear();
        cdmt.getMontants().addAll(montants);
        cdmt.getIndicateurs().clear();
        cdmt.getIndicateurs().addAll(indicateurs);
        cdmtRepository.saveAndFlush(cdmt);
        return fiche(exercice, programme);
    }

    @Transactional
    public CdmtOutput soumettreCdmt(DossierProgrammeInput input) {
        utilsService.hasPermission(Permissions.PROGRAMMER_BUDGET);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        ElementProgrammatiqueEntity programme = programmes.programme(input.programmeId());
        programmes.exigerChef(programme);
        CdmtEntity cdmt = enregistre(exercice, programme);
        cdmt.getCircuit().exigerBrouillon(OBJET);
        List<String> aSaisir = fiche(exercice, programme).aSaisir();
        if (!aSaisir.isEmpty()) {
            throw new ConflitMetierException("CDMT_INCOMPLET", "Il manque un montant annuel aux activités "
                    + String.join(", ", aSaisir) + ".", Map.of("activites", aSaisir));
        }
        cdmt.getCircuit().soumettre(moi(), horloge.instant());
        cdmtRepository.saveAndFlush(cdmt);
        avancement.cdmtChange(exercice.getId());
        destinataires.prevenir(ActeurCampagne.GROUPE_DE_TRAVAIL, exercice.getId(), moi(), "CDMT à valider",
                "Le CDMT " + exercice.getAnnee() + "-" + (exercice.getAnnee() + ANNEES - 1) + " du programme "
                        + programme.getCode() + " est soumis au groupe de travail.");
        return fiche(exercice, programme);
    }

    /** Par le bureau du groupe de travail : le CDMT est figé pour la campagne. */
    @Transactional
    public CdmtOutput validerCdmt(DossierProgrammeInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        groupe.exigerBureau(exercice.getId());
        ElementProgrammatiqueEntity programme = programmes.programme(input.programmeId());
        CdmtEntity cdmt = enregistre(exercice, programme);
        cdmt.getCircuit().valider(moi(), horloge.instant(), OBJET);
        cdmtRepository.saveAndFlush(cdmt);
        avancement.cdmtChange(exercice.getId());
        prevenirChef(programme, "CDMT validé", "Le groupe de travail a validé le CDMT du programme "
                + programme.getCode() + " : son projet de performance peut commencer.");
        return fiche(exercice, programme);
    }

    @Transactional
    public CdmtOutput renvoyerCdmt(RenvoyerDossierInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        groupe.exigerBureau(exercice.getId());
        ElementProgrammatiqueEntity programme = programmes.programme(input.programmeId());
        CdmtEntity cdmt = enregistre(exercice, programme);
        cdmt.getCircuit().renvoyer(texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif du renvoi."), OBJET);
        cdmtRepository.saveAndFlush(cdmt);
        avancement.cdmtChange(exercice.getId());
        prevenirChef(programme, "CDMT à revoir", cdmt.getCircuit().getMotifRenvoi());
        return fiche(exercice, programme);
    }

    // ─── Consolidation ──────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public ProgrammationOutput consulterProgrammation(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.exercice(annee);
        List<ElementProgrammatiqueEntity> actifs = programmes.nomenclature().programmes();
        Map<UUID, ProgrammeOutput> fiches = programmes.fiches(actifs);
        Map<UUID, CdmtEntity> cdmts = cdmtRepository.findByExerciceId(exercice.getId()).stream()
                .collect(Collectors.toMap(CdmtEntity::getProgrammeId, Function.identity()));
        Map<UUID, EtatDossier> performances = performanceRepository.findByExerciceId(exercice.getId()).stream()
                .collect(Collectors.toMap(PerformanceEntity::getProgrammeId, p -> p.getCircuit().getEtat()));
        long[] totaux = new long[ANNEES];
        int enAttente = 0;
        List<ProgrammeSuivi> suivis = new ArrayList<>();
        for (ElementProgrammatiqueEntity p : actifs) {
            CdmtEntity cdmt = cdmts.get(p.getId());
            List<Long> siens = IntStream.range(0, ANNEES).mapToObj(i -> cdmt == null ? 0L : cdmt.getMontants().stream()
                    .filter(m -> m.getAnnee() == annee + i).mapToLong(MontantCdmt::getMontant).sum()).toList();
            if (cdmt != null && cdmt.getCircuit().valide()) {
                IntStream.range(0, ANNEES).forEach(i -> totaux[i] += siens.get(i));
            } else {
                enAttente++;
            }
            suivis.add(new ProgrammeSuivi(fiches.get(p.getId()), programmes.estLeChef(p),
                    cdmt == null ? null : cdmt.getCircuit().getEtat(), performances.get(p.getId()), siens));
        }
        return new ProgrammationOutput(annee, annees(annee), suivis, Arrays.stream(totaux).boxed().toList(), enAttente);
    }

    /** Une rangée par activité des CDMT validés. */
    private record LigneConsolidee(String programme, String code, String libelle, List<Long> montants,
                                   String indicateurs) {
    }

    @Transactional(readOnly = true)
    public FichierExport exporterCdmtConsolide(ExporterCampagneInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.exercice(input.annee());
        ProgrammationOutput suivi = consulterProgrammation(input.annee());
        List<LigneConsolidee> lignes = new ArrayList<>();
        for (ProgrammeSuivi p : suivi.programmes()) {
            if (p.cdmt() != EtatDossier.VALIDE) {
                continue;
            }
            CdmtOutput cdmt = fiche(exercice, programmes.programme(p.programme().id()));
            cdmt.activites().forEach(a -> lignes.add(new LigneConsolidee(p.programme().code(), a.code(), a.libelle(),
                    a.montants(), a.indicateurs().stream().map(i -> i.libelle() + " (" + i.unite() + ") : "
                    + i.cibles().stream().map(c -> c == null ? "—" : c.stripTrailingZeros().toPlainString())
                    .collect(Collectors.joining(" ; "))).collect(Collectors.joining("\n")))));
            lignes.add(new LigneConsolidee(p.programme().code(), "", "Total " + p.programme().libelle(), cdmt.totaux(), ""));
        }
        lignes.add(new LigneConsolidee("", "", "Total SODEPA", suivi.totaux(), ""));
        List<Colonne<LigneConsolidee>> colonnes = new ArrayList<>(List.of(
                Colonne.texte("Programme", 12, LigneConsolidee::programme), Colonne.texte("Activité", 16, LigneConsolidee::code),
                Colonne.texte("Libellé", 40, LigneConsolidee::libelle)));
        IntStream.range(0, ANNEES).forEach(i -> colonnes.add(Colonne.montant(String.valueOf(input.annee() + i),
                l -> l.montants().get(i))));
        colonnes.add(Colonne.texte("Indicateurs et cibles", 44, LigneConsolidee::indicateurs));
        return export.exporter("cdmt-" + input.annee(), "CDMT consolidé " + input.annee() + "-"
                        + (input.annee() + ANNEES - 1), input.format(), colonnes,
                List.of(suivi.enAttente() == 0 ? "Tous les programmes sont validés"
                        : suivi.enAttente() + " programme(s) sans CDMT validé, non comptés"), lignes);
    }

    // ─── Règles et sorties ──────────────────────────────────────────────────

    private CdmtEntity enregistre(ExerciceBudgetaireEntity exercice, ElementProgrammatiqueEntity programme) {
        return cdmtRepository.findByExerciceIdAndProgrammeId(exercice.getId(), programme.getId())
                .orElseThrow(() -> new ConflitMetierException("DOSSIER_NON_SOUMIS",
                        "Le CDMT du programme " + programme.getCode() + " n'est pas encore enregistré."));
    }

    private CdmtOutput fiche(ExerciceBudgetaireEntity exercice, ElementProgrammatiqueEntity programme) {
        Optional<CdmtEntity> enregistre = cdmtRepository.findByExerciceIdAndProgrammeId(exercice.getId(),
                programme.getId());
        List<ElementProgrammatiqueEntity> activites = programmes.nomenclature().activites(programme.getId());
        Contenu contenu = enregistre.map(c -> lire(c, 0)).orElseGet(() -> depart(exercice, programme, activites));
        long[] totaux = new long[ANNEES];
        List<String> aSaisir = new ArrayList<>();
        List<ActiviteCdmt> sorties = activites.stream().map(a -> {
            Long[] montants = contenu.montants().getOrDefault(a.getId(), new Long[ANNEES]);
            for (int i = 0; i < ANNEES; i++) {
                totaux[i] += montants[i] == null ? 0 : montants[i];
            }
            if (Arrays.stream(montants).anyMatch(Objects::isNull)) {
                aSaisir.add(a.getCode());
            }
            return new ActiviteCdmt(a.getId(), a.getCode(), a.getLibelle(), Arrays.asList(montants),
                    contenu.indicateurs().getOrDefault(a.getId(), List.of()));
        }).toList();
        CircuitDossier circuit = enregistre.map(CdmtEntity::getCircuit).orElseGet(CircuitDossier::new);
        boolean ouverte = enCours.estOuverte(exercice);
        return new CdmtOutput(exercice.getAnnee(), annees(exercice.getAnnee()), programmes.fiche(programme),
                programmes.dossier(circuit), contenu.reprisDe(), sorties, Arrays.stream(totaux).boxed().toList(), aSaisir,
                ouverte && circuit.brouillon() && programmes.estLeChef(programme)
                        && utilsService.detientUnePermission(Permissions.PROGRAMMER_BUDGET),
                ouverte && circuit.soumis() && groupe.estAuBureau(exercice.getId())
                        && !moi().equals(circuit.getSoumisPar()));
    }

    /** Le CDMT validé de la campagne précédente décalé d'un an ; à défaut, les indicateurs de la nomenclature. */
    private Contenu depart(ExerciceBudgetaireEntity exercice, ElementProgrammatiqueEntity programme,
                           List<ElementProgrammatiqueEntity> activites) {
        Optional<CdmtEntity> precedent = exerciceRepository.findByAnnee(exercice.getAnnee() - 1)
                .flatMap(x -> cdmtRepository.findByExerciceIdAndProgrammeId(x.getId(), programme.getId()))
                .filter(c -> c.getCircuit().valide());
        if (precedent.isPresent()) {
            Contenu repris = lire(precedent.get(), 1);
            return new Contenu(repris.montants(), repris.indicateurs(), exercice.getAnnee() - 1);
        }
        return new Contenu(Map.of(), activites.stream().collect(Collectors.toMap(ElementProgrammatiqueEntity::getId,
                a -> a.getIndicateurs().stream().map(i -> new IndicateurTriennal(i.getLibelle(), i.getUnite(),
                        Arrays.asList(i.getCible(), null, null))).toList())), null);
    }

    /** @param decalage 1 pour lire le CDMT précédent depuis sa deuxième année */
    private Contenu lire(CdmtEntity cdmt, int decalage) {
        int premiere = exerciceRepository.findById(cdmt.getExerciceId()).orElseThrow().getAnnee() + decalage;
        Map<UUID, Long[]> montants = new HashMap<>();
        cdmt.getMontants().stream().filter(m -> m.getAnnee() >= premiere).forEach(m ->
                montants.computeIfAbsent(m.getActiviteId(), k -> new Long[ANNEES])[m.getAnnee() - premiere] = m.getMontant());
        Map<UUID, List<IndicateurTriennal>> indicateurs = new HashMap<>();
        cdmt.getIndicateurs().forEach(i -> {
            BigDecimal[] cibles = Arrays.copyOfRange(new BigDecimal[]{i.getCible1(), i.getCible2(), i.getCible3()},
                    decalage, decalage + ANNEES);
            indicateurs.computeIfAbsent(i.getActiviteId(), k -> new ArrayList<>())
                    .add(new IndicateurTriennal(i.getLibelle(), i.getUnite(), Arrays.asList(cibles)));
        });
        return new Contenu(montants, indicateurs, null);
    }

    private void prevenirChef(ElementProgrammatiqueEntity programme, String titre, String message) {
        if (programme.getResponsableId() != null) {
            destinataires.prevenir(Set.of(programme.getResponsableId()), moi(), titre, message);
        }
    }

    private static List<Integer> annees(int premiere) {
        return IntStream.range(premiere, premiere + ANNEES).boxed().toList();
    }

    private static <T> T rang(List<T> valeurs, int i) {
        return valeurs == null || valeurs.size() <= i ? null : valeurs.get(i);
    }

    static String libelleIndicateur(String libelle) {
        return texte(libelle, 255, "INDICATEUR_INCOMPLET", "Donnez un libellé à chaque indicateur.");
    }

    static String uniteIndicateur(String unite) {
        return texte(unite, 30, "INDICATEUR_INCOMPLET", "Donnez une unité à chaque indicateur.");
    }

    static BigDecimal cible(BigDecimal cible) {
        if (cible != null && (cible.signum() < 0 || cible.precision() - cible.scale() > 14)) {
            throw new RequeteInvalideException("CIBLE_INVALIDE", "Une cible est un nombre positif ou nul.");
        }
        return cible;
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
