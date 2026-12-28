package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.GesteReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.LigneReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.AvisComiteOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ClassementOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ClassementOutput.CritereOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.DecisionReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.EtapeReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ExecutionReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.LigneReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.NoteTechniqueOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.NoteTechniqueOutput.PointAnalyseOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.RecevabiliteOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.SaisineTutelleOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.SituationReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.TableauRectifieOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ClassementReallocation.Classement;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.AvisComiteEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.EtapeReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.PieceReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.SaisineTutelleEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.VersionRectifieeEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.AvisComiteRepository;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.EtapeReallocationRepository;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.PieceReallocationRepository;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.ReallocationRepository;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.SaisineTutelleRepository;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.VersionRectifieeRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Lecture d'une demande de réallocation : accès, gestes possibles, fiches. */
@Component
@RequiredArgsConstructor
public class DossierReallocation {

    private final ReallocationRepository reallocationRepository;
    private final EtapeReallocationRepository etapeRepository;
    private final PieceReallocationRepository pieceRepository;
    private final AvisComiteRepository avisRepository;
    private final SaisineTutelleRepository saisineRepository;
    private final VersionRectifieeRepository versionRepository;
    private final LignesDepense lignesDepense;
    private final PerimetreBudgetaire perimetre;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;

    // ─── Accès ──────────────────────────────────────────────────────────────

    public ReallocationEntity accessible(UUID reallocationId) {
        return dansLePerimetre(reallocationRepository.findById(reallocationId));
    }

    /**
     * La demande, verrouillée jusqu'à la fin de la transaction, si l'utilisateur
     * peut faire ce geste maintenant. L'appelant a contrôlé son habilitation.
     */
    public ReallocationEntity aModifier(UUID reallocationId, GesteReallocation geste) {
        ReallocationEntity r = dansLePerimetre(reallocationRepository.verrouiller(reallocationId));
        if (!geste.etats().contains(r.getEtat())) {
            throw new ConflitMetierException("ETAT_REALLOCATION", "À l'état « " + r.getEtat().libelle()
                    + " », la demande " + r.getNumero() + " ne peut pas " + geste.libelle() + ".",
                    Map.of("etat", r.getEtat()));
        }
        String moi = moi();
        boolean demandeur = moi.equals(r.getDemandeur());
        switch (geste.personne()) {
            case TOUTE -> {
                // L'habilitation suffit.
            }
            case LE_DEMANDEUR -> {
                if (!demandeur) {
                    throw new ConflitMetierException("DEMANDE_D_UN_AUTRE",
                            "Seul son auteur peut répondre pour la demande " + r.getNumero() + ", ou l'abandonner.");
                }
            }
            case PAS_LE_DEMANDEUR, NOUVELLE -> {
                if (demandeur) {
                    throw new ConflitMetierException("REALLOCATION_PAR_SON_AUTEUR", "Vous êtes l'auteur de la demande "
                            + r.getNumero() + " : une autre personne la traite (règle des quatre yeux).");
                }
                if (geste.personne() == GesteReallocation.Personne.NOUVELLE
                        && aFranchiUneEtape(r, moi, etapeRepository.findByReallocationIdOrderByRang(r.getId()))) {
                    throw new ConflitMetierException("DEUX_ETAPES_MEME_PERSONNE", "Vous avez déjà franchi une étape de la "
                            + "demande " + r.getNumero() + " : une autre personne fait la suivante (RG-BUD-035).");
                }
            }
        }
        return r;
    }

    private ReallocationEntity dansLePerimetre(Optional<ReallocationEntity> trouvee) {
        ReallocationEntity r = trouvee
                .orElseThrow(() -> new RessourceIntrouvableException("Cette demande de réallocation n'existe pas."));
        Perimetre portee = perimetre.courant();
        if (!portee.couvre(r.getStructureSourceId()) && !portee.couvre(r.getStructureCibleId())
                && !moi().equals(r.getDemandeur())) {
            throw new AccesRefuseException("La demande " + r.getNumero()
                    + " ne touche aucune structure de votre périmètre budgétaire.");
        }
        return r;
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }

    private static boolean aFranchiUneEtape(ReallocationEntity r, String moi, List<EtapeReallocationEntity> etapes) {
        return etapes.stream().anyMatch(e -> e.getAction().duCircuit() && moi.equals(e.getActeur())
                && e.getCycle().equals(r.getCycle()));
    }

    /** Mêmes règles que {@link #aModifier}, pour que l'écran ne propose que ce qui aboutira. */
    private List<GesteReallocation> gestes(ReallocationEntity r, List<EtapeReallocationEntity> etapes,
                                           boolean reponseAttendue) {
        String moi = moi();
        boolean demandeur = moi.equals(r.getDemandeur());
        boolean nouvelle = !demandeur && !aFranchiUneEtape(r, moi, etapes);
        return Arrays.stream(GesteReallocation.values())
                .filter(g -> g.etats().contains(r.getEtat()))
                .filter(g -> switch (g.personne()) {
                    case TOUTE -> true;
                    case LE_DEMANDEUR -> demandeur;
                    case PAS_LE_DEMANDEUR -> !demandeur;
                    case NOUVELLE -> nouvelle;
                })
                .filter(g -> g != GesteReallocation.PRENDRE_MESURE || r.getUrgence().exceptionnelle())
                .filter(g -> g != GesteReallocation.REPONDRE_TUTELLE || reponseAttendue)
                .filter(g -> utilsService.detientUnePermission(g.permission()))
                .toList();
    }

    // ─── Fiches ─────────────────────────────────────────────────────────────

    /** Enregistre la demande et rend son dossier à jour. */
    ReallocationDetailOutput enregistrer(ReallocationEntity r) {
        return detail(reallocationRepository.saveAndFlush(r));
    }

    Map<UUID, LigneReallocation> lignes(Collection<ReallocationEntity> demandes) {
        Set<UUID> ids = demandes.stream().flatMap(r -> Stream.of(r.getLigneSourceId(), r.getLigneCibleId()))
                .collect(Collectors.toSet());
        return ids.isEmpty() ? Map.of() : reallocationRepository.lignes(ids).stream()
                .collect(Collectors.toMap(LigneReallocation::id, Function.identity()));
    }

    public List<ReallocationOutput> fiches(List<ReallocationEntity> demandes) {
        return fiches(demandes, lignes(demandes));
    }

    private List<ReallocationOutput> fiches(List<ReallocationEntity> demandes, Map<UUID, LigneReallocation> lignes) {
        Map<UUID, String> structures = lignesDepense.structures(lignes.values().stream()
                .map(LigneReallocation::structureId).collect(Collectors.toSet()));
        Map<UUID, Integer> annees = lignesDepense.annees(demandes.stream().map(ReallocationEntity::getExerciceId)
                .collect(Collectors.toSet()));
        NomsActeurs noms = circuit.noms(demandes.stream().map(ReallocationEntity::getDemandeur));
        return demandes.stream().map(r -> new ReallocationOutput(r.getId(), r.getNumero(), r.getExerciceId(),
                annees.getOrDefault(r.getExerciceId(), 0), ligne(lignes.get(r.getLigneSourceId()), structures),
                ligne(lignes.get(r.getLigneCibleId()), structures), r.getMontant(), r.getObjet(), r.getUrgence(),
                r.getUrgence().libelle(), r.getUrgence().exceptionnelle(), r.getNiveau().numero(),
                r.getNiveau().libelle(), r.getEtat(), r.getEtat().libelle(), r.getDemandeur(),
                noms.de(r.getDemandeur()), r.getDemandeLe(), r.getEcheanceAvis(), r.getDecisionNumero(),
                r.getDecideeLe(), r.isMesureConservatoire(), r.getResolutionReference(), r.getExecuteeLe())).toList();
    }

    private static LigneReallocationOutput ligne(LigneReallocation l, Map<UUID, String> structures) {
        return new LigneReallocationOutput(l.id(), l.reference(), l.libelleElement(), l.libelleNature(),
                l.structureId(), structures.get(l.structureId()));
    }

    static ClassementOutput classement(Classement c) {
        return new ClassementOutput(c.niveau().numero(), c.niveau().libelle(), c.taux(), c.seuil(), c.dejaRealloue(),
                c.criteres().stream().map(k -> new CritereOutput(k, k.libelle())).toList());
    }

    public ReallocationDetailOutput detail(ReallocationEntity r) {
        Map<UUID, LigneReallocation> lignes = lignes(List.of(r));
        LigneReallocation source = lignes.get(r.getLigneSourceId());
        LigneReallocation cible = lignes.get(r.getLigneCibleId());
        List<EtapeReallocationEntity> etapes = etapeRepository.findByReallocationIdOrderByRang(r.getId());
        List<PieceReallocationEntity> pieces = pieceRepository.findByReallocationIdOrderByDeposeLe(r.getId());
        List<SaisineTutelleEntity> saisines = saisineRepository.findByReallocationIdOrderBySaisieLe(r.getId());
        Optional<AvisComiteEntity> avis = avisRepository.findById(r.getId());
        NomsActeurs noms = circuit.noms(Stream.of(
                Stream.of(r.getAnalyseePar(), r.getDecideePar(), r.getExecuteePar()),
                avis.stream().map(AvisComiteEntity::getEnregistrePar),
                etapes.stream().map(EtapeReallocationEntity::getActeur),
                pieces.stream().map(PieceReallocationEntity::getDeposePar)).flatMap(Function.identity()));

        return new ReallocationDetailOutput(fiches(List.of(r), lignes).getFirst(), r.getJustification(), r.getImpact(),
                r.getRisques(),
                classement(new Classement(r.getNiveau(), r.getTaux(), r.getSeuil(), r.getDejaRealloue(),
                        new LinkedHashSet<>(r.listeDesCriteres()))),
                r.getEtat().executee() || r.getEtat().sansEffet() ? null : recevabilite(r, source, cible),
                r.getEtat() == EtatReallocation.COMPLEMENT_DEMANDE ? r.getComplementQuestion() : null,
                r.getAnalyseePar() == null ? null : note(r, noms),
                avis.map(a -> avis(a, noms)).orElse(null),
                saisines.stream().map(s -> new SaisineTutelleOutput(s.getId(), s.getTutelle(), s.getTutelle().libelle(),
                        s.getSaisieLe(), s.getReferenceCourrier(), s.getRepondueLe(), s.getReferenceReponse())).toList(),
                r.getDecisionNumero() == null ? null : new DecisionReallocationOutput(r.getDecisionNumero(),
                        noms.de(r.getDecideePar()), r.getDecideeLe(), r.isMesureConservatoire(),
                        r.getMesureJustification(), r.getResolutionReference(), r.getResolutionDate()),
                r.getOperationId() == null ? null : new ExecutionReallocationOutput(noms.de(r.getExecuteePar()),
                        r.getExecuteeLe(), versionRepository.findByReallocationId(r.getId())
                        .map(VersionRectifieeEntity::getRang).orElse(0), tableau(r, source, cible)),
                r.getMotifRetour(), r.getMotifCloture(),
                pieces.stream().map(p -> new PieceOutput(p.getId(), p.getType().name(), p.getType().libelle(),
                        p.getNom(), noms.de(p.getDeposePar()), p.getDeposeLe())).toList(),
                etapes.stream().map(e -> new EtapeReallocationOutput(e.getAction(), e.getAction().libelle(),
                        noms.de(e.getActeur()), e.getLe(), e.getCommentaire())).toList(),
                gestes(r, etapes, saisines.stream().anyMatch(s -> s.getRepondueLe() == null)));
    }

    /** Une unité qui demande le crédit d'une autre n'apprend pas ce qu'il en reste. */
    private RecevabiliteOutput recevabilite(ReallocationEntity r, LigneReallocation source, LigneReallocation cible) {
        Perimetre portee = perimetre.courant();
        boolean sourceVisible = portee.couvre(source.structureId());
        return new RecevabiliteOutput(sourceVisible ? situation(source) : null,
                portee.couvre(cible.structureId()) ? situation(cible) : null,
                sourceVisible ? source.disponible() >= r.getMontant() : null,
                sourceVisible ? Math.max(0, source.disponible()) : null);
    }

    private static SituationReallocationOutput situation(LigneReallocation l) {
        return new SituationReallocationOutput(l.creditInitial(), l.creditOuvert(), l.misDeCote(), l.engage(),
                l.disponible());
    }

    private static NoteTechniqueOutput note(ReallocationEntity r, NomsActeurs noms) {
        return new NoteTechniqueOutput(r.getNoteSynthese(), r.getAnalyse().stream()
                .map(p -> new PointAnalyseOutput(p.point(), p.point().libelle(), p.satisfait(), p.observation())).toList(),
                noms.de(r.getAnalyseePar()), r.getAnalyseeLe());
    }

    private static AvisComiteOutput avis(AvisComiteEntity a, NomsActeurs noms) {
        return new AvisComiteOutput(a.getSeanceLe(), List.copyOf(a.getMembres()), a.getSens(), a.getSens().libelle(),
                a.getOpportunite(), a.getRegularite(), a.getSoutenabilite(), a.getPriorite(), a.getFinancement(),
                noms.de(a.getEnregistrePar()), a.getEnregistreLe());
    }

    private static TableauRectifieOutput tableau(ReallocationEntity r, LigneReallocation source, LigneReallocation cible) {
        return new TableauRectifieOutput(source.reference(), source.libelle(), source.creditInitial(),
                r.getSourceCreditOuvert(), r.getSourceConsomme(), r.getSourceCreditOuvert() - r.getSourceConsomme(),
                r.getMontant(), cible.reference(), cible.libelle(), cible.creditInitial(),
                r.getCibleCreditOuvert() + r.getMontant());
    }
}
