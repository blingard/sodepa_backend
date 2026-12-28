package com.sodepa.erp.budgetaire.programmation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneEnCours;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.DestinatairesCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.MembresGroupe;
import com.sodepa.erp.budgetaire.commun.export.Colonne;
import com.sodepa.erp.budgetaire.commun.export.ExportListe;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.TableauExport;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;
import com.sodepa.erp.budgetaire.programmation.application.inputs.DossierProgrammeInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ExporterCampagneInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerPerformanceInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RenvoyerDossierInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.PerformanceOutput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.PerformanceOutput.ActivitePerformance;
import com.sodepa.erp.budgetaire.programmation.application.outputs.PerformanceOutput.IndicateurAnnuel;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CdmtEntity;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CircuitDossier;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.IndicateurCdmt;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.IndicateurPerformance;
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

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Projets de performance annuels, dont la réunion fait le PPA (US-BUD-506,
 * US-BUD-510).
 *
 * <p>
 * Les activités et leurs montants viennent du CDMT validé et ne se saisissent
 * pas ici ; ses indicateurs sont le point de départ, que le chef de programme
 * complète.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class PerformanceAdapter {

    private static final String OBJET = "Le projet de performance";

    private final PerformanceRepository performanceRepository;
    private final CdmtRepository cdmtRepository;
    private final CampagneEnCours enCours;
    private final ProgrammesCampagne programmes;
    private final AvancementProgrammation avancement;
    private final MembresGroupe groupe;
    private final DestinatairesCampagne destinataires;
    private final ExportListe export;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional(readOnly = true)
    public PerformanceOutput consulterPerformance(DossierProgrammeInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        return fiche(enCours.exercice(input.annee()), programmes.programme(input.programmeId()));
    }

    @Transactional
    public PerformanceOutput redigerPerformance(RedigerPerformanceInput input) {
        utilsService.hasPermission(Permissions.PROGRAMMER_BUDGET);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        ElementProgrammatiqueEntity programme = programmes.programme(input.programmeId());
        programmes.exigerChef(programme);
        CdmtEntity cdmt = cdmtValide(exercice, programme).orElseThrow(() -> new ConflitMetierException("CDMT_NON_VALIDE",
                "Le projet de performance reprend le CDMT : le groupe de travail doit d'abord le valider."));
        PerformanceEntity projet = performanceRepository.findByExerciceIdAndProgrammeId(exercice.getId(),
                programme.getId()).orElseGet(() -> PerformanceEntity.builder().id(UUID.randomUUID())
                .exerciceId(exercice.getId()).programmeId(programme.getId()).build());
        projet.getCircuit().exigerBrouillon(OBJET);
        Set<UUID> connues = montants(cdmt, exercice.getAnnee()).keySet();
        List<IndicateurPerformance> indicateurs = new ArrayList<>();
        for (RedigerPerformanceInput.ActivitePerformanceSaisie a : input.activites() == null ? List.<RedigerPerformanceInput.ActivitePerformanceSaisie>of()
                : input.activites()) {
            if (!connues.contains(a.activiteId())) {
                throw new RequeteInvalideException("ACTIVITE_INCONNUE", "Une activité n'est pas dans le CDMT validé.");
            }
            (a.indicateurs() == null ? List.<RedigerPerformanceInput.CibleActivite>of() : a.indicateurs())
                    .forEach(i -> indicateurs.add(new IndicateurPerformance(a.activiteId(),
                            CdmtAdapter.libelleIndicateur(i.libelle()), CdmtAdapter.uniteIndicateur(i.unite()),
                            CdmtAdapter.cible(i.cible()))));
        }
        projet.setStrategie(facultatif(input.strategie()));
        projet.setObjectifs(facultatif(input.objectifs()));
        projet.setMoyens(facultatif(input.moyens()));
        projet.getIndicateurs().clear();
        projet.getIndicateurs().addAll(indicateurs);
        performanceRepository.saveAndFlush(projet);
        return fiche(exercice, programme);
    }

    /** Refusé tant qu'une activité n'a pas d'indicateur avec une cible. */
    @Transactional
    public PerformanceOutput soumettrePerformance(DossierProgrammeInput input) {
        utilsService.hasPermission(Permissions.PROGRAMMER_BUDGET);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        ElementProgrammatiqueEntity programme = programmes.programme(input.programmeId());
        programmes.exigerChef(programme);
        PerformanceEntity projet = enregistre(exercice, programme);
        projet.getCircuit().exigerBrouillon(OBJET);
        PerformanceOutput fiche = fiche(exercice, programme);
        if (!fiche.sansCible().isEmpty()) {
            throw new ConflitMetierException("ACTIVITE_SANS_CIBLE", "Donnez un indicateur et sa cible aux activités "
                    + String.join(", ", fiche.sansCible()) + ".", Map.of("activites", fiche.sansCible()));
        }
        if (projet.getStrategie() == null || projet.getObjectifs() == null) {
            throw new ConflitMetierException("PROJET_INCOMPLET", "Rédigez la stratégie et les objectifs du programme.");
        }
        projet.getCircuit().soumettre(moi(), horloge.instant());
        performanceRepository.saveAndFlush(projet);
        avancement.performanceChangee(exercice.getId());
        destinataires.prevenir(ActeurCampagne.GROUPE_DE_TRAVAIL, exercice.getId(), moi(),
                "Projet de performance à valider", "Le projet de performance " + exercice.getAnnee() + " du programme "
                        + programme.getCode() + " est soumis au groupe de travail.");
        return fiche(exercice, programme);
    }

    @Transactional
    public PerformanceOutput validerPerformance(DossierProgrammeInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        groupe.exigerBureau(exercice.getId());
        ElementProgrammatiqueEntity programme = programmes.programme(input.programmeId());
        PerformanceEntity projet = enregistre(exercice, programme);
        projet.getCircuit().valider(moi(), horloge.instant(), OBJET);
        performanceRepository.saveAndFlush(projet);
        avancement.performanceChangee(exercice.getId());
        prevenirChef(programme, "Projet de performance validé", "Le groupe de travail a validé le projet de performance "
                + "du programme " + programme.getCode() + " : ses activités peuvent être déclinées en tâches et chiffrées.");
        return fiche(exercice, programme);
    }

    @Transactional
    public PerformanceOutput renvoyerPerformance(RenvoyerDossierInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        groupe.exigerBureau(exercice.getId());
        ElementProgrammatiqueEntity programme = programmes.programme(input.programmeId());
        PerformanceEntity projet = enregistre(exercice, programme);
        projet.getCircuit().renvoyer(texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif du renvoi."),
                OBJET);
        performanceRepository.saveAndFlush(projet);
        avancement.performanceChangee(exercice.getId());
        prevenirChef(programme, "Projet de performance à revoir", projet.getCircuit().getMotifRenvoi());
        return fiche(exercice, programme);
    }

    /** Montant de chaque activité pour l'année, d'après le CDMT validé ; vide s'il ne l'est pas. */
    @Transactional(readOnly = true)
    public Map<UUID, Long> plafondsDesActivites(ExerciceBudgetaireEntity exercice, UUID programmeId) {
        return cdmtRepository.findByExerciceIdAndProgrammeId(exercice.getId(), programmeId)
                .filter(c -> c.getCircuit().valide()).map(c -> montants(c, exercice.getAnnee())).orElse(Map.of());
    }

    /** Une rangée par indicateur du PPA. */
    private record LignePpa(String programme, String activite, Long montant, String indicateur, String cible) {
    }

    /** Projet de performance annuel : les projets validés, réunis (US-BUD-510). */
    @Transactional(readOnly = true)
    public FichierExport exporterPpa(ExporterCampagneInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.exercice(input.annee());
        List<ElementProgrammatiqueEntity> actifs = programmes.nomenclature().programmes();
        List<TableauExport> tableaux = new ArrayList<>();
        List<String> absents = new ArrayList<>();
        List<Colonne<LignePpa>> colonnes = List.of(Colonne.texte("Activité", 44, LignePpa::activite),
                Colonne.montant("Montant " + input.annee(), LignePpa::montant),
                Colonne.texte("Indicateur", 36, LignePpa::indicateur), Colonne.texte("Cible", 16, LignePpa::cible));
        for (ElementProgrammatiqueEntity p : actifs) {
            PerformanceOutput projet = fiche(exercice, p);
            if (projet.dossier().etat() != EtatDossier.VALIDE) {
                absents.add(p.getCode());
                continue;
            }
            List<LignePpa> lignes = new ArrayList<>();
            projet.activites().forEach(a -> {
                boolean premiere = true;
                for (PerformanceOutput.IndicateurAnnuel i : a.indicateurs()) {
                    lignes.add(new LignePpa(p.getCode(), premiere ? a.code() + " — " + a.libelle() : "",
                            premiere ? a.montant() : null, i.libelle(), i.cible() == null ? ""
                            : i.cible().stripTrailingZeros().toPlainString() + " " + i.unite()));
                    premiere = false;
                }
            });
            List<String> contexte = new ArrayList<>(List.of("Responsable : " + projet.programme().responsable(),
                    "Stratégie : " + projet.strategie(), "Objectifs : " + projet.objectifs()));
            if (projet.moyens() != null) {
                contexte.add("Moyens : " + projet.moyens());
            }
            tableaux.add(ExportListe.tableau(p.getCode() + " — " + p.getLibelle(), contexte, colonnes, lignes));
        }
        tableaux.addFirst(new TableauExport("Projet de performance annuel " + input.annee(), List.of(
                tableaux.size() + " programme(s) validé(s)" + (absents.isEmpty() ? ""
                        : " ; sans projet validé : " + String.join(", ", absents)), export.edition()), List.of(), List.of()));
        return export.exporter("ppa-" + input.annee(), input.format(), tableaux);
    }

    // ─── Règles et sorties ──────────────────────────────────────────────────

    private Optional<CdmtEntity> cdmtValide(ExerciceBudgetaireEntity exercice, ElementProgrammatiqueEntity programme) {
        return cdmtRepository.findByExerciceIdAndProgrammeId(exercice.getId(), programme.getId())
                .filter(c -> c.getCircuit().valide());
    }

    /** Une activité sans crédit cette année-là n'est pas dans le projet annuel. */
    private static Map<UUID, Long> montants(CdmtEntity cdmt, int annee) {
        return cdmt.getMontants().stream().filter(m -> m.getAnnee() == annee && m.getMontant() > 0)
                .collect(Collectors.toMap(MontantCdmt::getActiviteId, MontantCdmt::getMontant));
    }

    private PerformanceEntity enregistre(ExerciceBudgetaireEntity exercice, ElementProgrammatiqueEntity programme) {
        return performanceRepository.findByExerciceIdAndProgrammeId(exercice.getId(), programme.getId())
                .orElseThrow(() -> new ConflitMetierException("DOSSIER_NON_SOUMIS", "Le projet de performance du programme "
                        + programme.getCode() + " n'est pas encore enregistré."));
    }

    private PerformanceOutput fiche(ExerciceBudgetaireEntity exercice, ElementProgrammatiqueEntity programme) {
        Optional<PerformanceEntity> enregistre = performanceRepository.findByExerciceIdAndProgrammeId(exercice.getId(),
                programme.getId());
        Optional<CdmtEntity> cdmt = cdmtValide(exercice, programme);
        Map<UUID, Long> montants = cdmt.map(c -> montants(c, exercice.getAnnee())).orElse(Map.of());
        Map<UUID, List<IndicateurAnnuel>> indicateurs = enregistre.map(p -> p.getIndicateurs().stream()
                .collect(Collectors.groupingBy(IndicateurPerformance::getActiviteId, Collectors.mapping(
                        i -> new IndicateurAnnuel(i.getLibelle(), i.getUnite(), i.getCible()), Collectors.toList()))))
                .orElseGet(() -> cdmt.map(c -> c.getIndicateurs().stream()
                        .collect(Collectors.groupingBy(IndicateurCdmt::getActiviteId, Collectors.mapping(
                                i -> new IndicateurAnnuel(i.getLibelle(), i.getUnite(), i.getCible1()),
                                Collectors.toList())))).orElse(Map.of()));
        ProgrammesCampagne.Nomenclature nomenclature = programmes.nomenclature();
        List<ActivitePerformance> activites = montants.entrySet().stream().map(m -> {
            ElementProgrammatiqueEntity a = nomenclature.de(m.getKey());
            return new ActivitePerformance(a.getId(), a.getCode(), a.getLibelle(), m.getValue(),
                    indicateurs.getOrDefault(a.getId(), List.of()));
        }).sorted(Comparator.comparing(ActivitePerformance::code)).toList();
        List<String> sansCible = activites.stream().filter(a -> a.indicateurs().stream()
                .noneMatch(i -> i.cible() != null)).map(ActivitePerformance::code).toList();
        CircuitDossier circuit = enregistre.map(PerformanceEntity::getCircuit).orElseGet(CircuitDossier::new);
        boolean ouverte = enCours.estOuverte(exercice);
        return new PerformanceOutput(exercice.getAnnee(), programmes.fiche(programme), programmes.dossier(circuit),
                cdmt.isPresent(), enregistre.map(PerformanceEntity::getStrategie).orElse(null),
                enregistre.map(PerformanceEntity::getObjectifs).orElse(null),
                enregistre.map(PerformanceEntity::getMoyens).orElse(null), activites, sansCible,
                ouverte && cdmt.isPresent() && circuit.brouillon() && programmes.estLeChef(programme)
                        && utilsService.detientUnePermission(Permissions.PROGRAMMER_BUDGET),
                ouverte && circuit.soumis() && groupe.estAuBureau(exercice.getId())
                        && !moi().equals(circuit.getSoumisPar()));
    }

    private void prevenirChef(ElementProgrammatiqueEntity programme, String titre, String message) {
        if (programme.getResponsableId() != null) {
            destinataires.prevenir(Set.of(programme.getResponsableId()), moi(), titre, message);
        }
    }

    private static String facultatif(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.strip();
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
