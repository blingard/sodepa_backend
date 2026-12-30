package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.application.ObjetPiece;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneEnCours;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.DestinatairesCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.MembresGroupe;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.PiecesCampagne;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.PerformanceAdapter;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.ProgrammesCampagne;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CircuitDossier;
import com.sodepa.erp.budgetaire.programmation.infrastructure.repo.PerformanceRepository;
import com.sodepa.erp.budgetaire.projet.application.EtatProjet;
import com.sodepa.erp.budgetaire.projet.application.TypeProposition;
import com.sodepa.erp.budgetaire.projet.application.VoletBudget;
import com.sodepa.erp.budgetaire.projet.application.inputs.DeclarerSansObjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.JoindreMaturationInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.LigneProposeeInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.LignePropositionInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.PropositionInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.RenvoyerPropositionInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProposeeOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput.ActiviteBudgetisee;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionResumeOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.RepriseExecutionOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.NomsDimensions.Noms;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PropositionEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PropositionLigneEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetBudgetRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.PropositionLigneRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.PropositionRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Propositions pour l'exercice préparé : PPA budgétisé des programmes et
 * avant-projets des unités (US-BUD-507, US-BUD-508, US-BUD-509).
 *
 * <p>
 * Une ligne proposée suit dès sa saisie les règles d'une ligne du budget : le
 * projet validé se charge alors sans surprise. Une proposition transmise ne
 * change plus ; le groupe de travail ou le Service du Budget peut la renvoyer.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PropositionAdapter {

    private static final String PROJET_VALIDE =
            "Le projet de budget est validé par le groupe de travail : ses propositions ne changent plus.";

    private final PropositionRepository propositionRepository;
    private final PropositionLigneRepository ligneRepository;
    private final ProjetBudgetRepository projetRepository;
    private final LigneBudgetaireAdapter lignesBudget;
    private final RepriseExecution reprise;
    private final AvancementPropositions avancement;
    private final NomsDimensions dimensions;
    private final ProgrammesCampagne programmes;
    private final PerformanceAdapter performances;
    private final PerformanceRepository performanceRepository;
    private final CampagneEnCours enCours;
    private final MembresGroupe groupe;
    private final PiecesCampagne pieces;
    private final DestinatairesCampagne destinataires;
    private final PerimetreBudgetaire perimetre;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Toutes celles qu'on attend, saisies ou non, parmi celles que l'utilisateur peut lire. */
    @Transactional(readOnly = true)
    public List<PropositionResumeOutput> listerPropositions(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.exercice(annee);
        Noms noms = dimensions.lire();
        List<PropositionEntity> saisies = propositionRepository.findByExerciceId(exercice.getId());
        Map<UUID, PropositionEntity> parObjet = saisies.stream()
                .collect(Collectors.toMap(PropositionEntity::objetId, Function.identity()));
        Map<UUID, List<PropositionLigneEntity>> lignes = ligneRepository.findByPropositionIdIn(saisies.stream()
                .map(PropositionEntity::getId).toList()).stream()
                .collect(Collectors.groupingBy(PropositionLigneEntity::getPropositionId));
        boolean tout = groupe.voitToutLeProjet(exercice.getId());
        Perimetre portee = perimetre.courant();
        List<PropositionResumeOutput> attendues = new ArrayList<>();
        noms.nomenclature().programmes().stream().filter(p -> tout || programmes.estLeChef(p))
                .forEach(p -> attendues.add(resume(TypeProposition.PPA, p.getId(), p.getCode() + " — " + p.getLibelle(),
                        parObjet.get(p.getId()), lignes, noms, prepare(TypeProposition.PPA, p.getId()))));
        noms.structures().values().stream().filter(StructureBudgetaireEntity::isActif)
                .filter(s -> tout || portee.couvre(s.getId()))
                .sorted(Comparator.comparing(s -> noms.structure(s.getId())))
                .forEach(s -> attendues.add(resume(TypeProposition.AVANT_PROJET, s.getId(), noms.structure(s.getId()),
                        parObjet.get(s.getId()), lignes, noms, prepare(TypeProposition.AVANT_PROJET, s.getId()))));
        return attendues;
    }

    @Transactional(readOnly = true)
    public PropositionBudgetOutput consulterProposition(PropositionInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.exercice(input.annee());
        exigerLecture(exercice, input);
        return fiche(exercice, input);
    }

    // ─── Saisie ─────────────────────────────────────────────────────────────

    @Transactional
    public PropositionBudgetOutput enregistrerLigne(LigneProposeeInput input) {
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.proposition().annee());
        PropositionEntity proposition = aSaisir(exercice, input.proposition());
        boolean ppa = proposition.getType() == TypeProposition.PPA;
        UUID structureId = ppa ? input.structureId() : proposition.getStructureId();
        controler(exercice, proposition, input, structureId);
        PropositionLigneEntity ligne = input.ligneId() == null
                ? PropositionLigneEntity.builder().id(UUID.randomUUID()).propositionId(proposition.getId()).build()
                : ligne(proposition, input.ligneId());
        boolean memeCombinaison = structureId.equals(ligne.getStructureId())
                && input.elementId().equals(ligne.getElementId()) && input.natureId().equals(ligne.getNatureId());
        if (!memeCombinaison) {
            // Les chiffres de l'exercice en cours étaient ceux de l'ancienne combinaison.
            ligne.setCreditPrecedent(null);
            ligne.setEngagePrecedent(null);
            ligne.setRealisePrecedent(null);
        }
        ligne.setVolet(ppa ? VoletBudget.ACTIVITES : input.volet());
        ligne.setStructureId(structureId);
        ligne.setElementId(input.elementId());
        ligne.setNatureId(input.natureId());
        ligne.setSourceId(input.sourceId());
        ligne.setMontant(input.montant());
        ligne.setJustification(input.justification() == null || input.justification().isBlank() ? null
                : texte(input.justification(), 1000, "JUSTIFICATION_TROP_LONGUE", "Raccourcissez la justification."));
        ligne.setSaisiePar(moi());
        ligne.setSaisieLe(horloge.instant());
        try {
            ligneRepository.saveAndFlush(ligne);
        } catch (DataIntegrityViolationException e) {
            throw new ConflitMetierException("LIGNE_EXISTANTE", "Cette proposition a déjà une ligne pour cette structure, "
                    + "cet élément et cette nature : modifiez-la.");
        }
        return fiche(exercice, input.proposition());
    }

    @Transactional
    public PropositionBudgetOutput supprimerLigne(LignePropositionInput input) {
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.proposition().annee());
        PropositionEntity proposition = aSaisir(exercice, input.proposition());
        ligneRepository.delete(ligne(proposition, input.ligneId()));
        ligneRepository.flush();
        return fiche(exercice, input.proposition());
    }

    /** Ajoute les lignes de l'exercice en cours ; une ligne déjà saisie n'est pas touchée (US-BUD-509). */
    @Transactional
    public RepriseExecutionOutput reprendreExecution(PropositionInput input) {
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        PropositionEntity proposition = aSaisir(exercice, input);
        RepriseExecution.Reprise lues = reprise.lire(exercice, proposition, moi());
        ligneRepository.saveAllAndFlush(lues.lignes());
        return new RepriseExecutionOutput(lues.lignes().size(), lues.ignorees(), fiche(exercice, input));
    }

    @Transactional
    public PropositionBudgetOutput joindreMaturation(JoindreMaturationInput input) {
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.proposition().annee());
        PropositionEntity proposition = aSaisir(exercice, input.proposition());
        pieces.deposer(exercice.getId(), ObjetPiece.AVANT_PROJET, proposition.getId(), input.document(),
                "Budget " + exercice.getAnnee() + ", élément de maturation");
        return fiche(exercice, input.proposition());
    }

    // ─── Transmission ───────────────────────────────────────────────────────

    @Transactional
    public PropositionBudgetOutput transmettreProposition(PropositionInput input) {
        utilsService.hasPermission(input.type() == TypeProposition.PPA ? Permissions.PROGRAMMER_BUDGET
                : Permissions.TRANSMETTRE_BUDGET_AVANT_PROJET);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        exigerAuteur(input);
        exigerSaisieOuverte(exercice, input);
        PropositionEntity proposition = propositionRepository.trouver(exercice.getId(), input.type(), input.objetId())
                .filter(p -> !ligneRepository.findByPropositionIdIn(List.of(p.getId())).isEmpty())
                .orElseThrow(() -> new ConflitMetierException("PROPOSITION_VIDE", "Saisissez d'abord vos propositions."));
        proposition.getCircuit().exigerBrouillon("Cette proposition");
        proposition.getCircuit().soumettre(moi(), horloge.instant());
        propositionRepository.saveAndFlush(proposition);
        avancement.changee(exercice.getId(), input.type());
        PropositionBudgetOutput fiche = fiche(exercice, input);
        boolean ppa = input.type() == TypeProposition.PPA;
        destinataires.prevenir(ActeurCampagne.GROUPE_DE_TRAVAIL, exercice.getId(), moi(),
                ppa ? "PPA budgétisé transmis" : "Avant-projet de budget transmis",
                fiche.libelle() + " a transmis ses propositions pour " + exercice.getAnnee() + " : "
                        + fcfa(fiche.depenses()) + " de dépenses.");
        List<String> depassements = fiche.activites().stream().filter(a -> a.depassement() > 0)
                .map(a -> a.code() + " de " + fcfa(a.depassement())).toList();
        if (!depassements.isEmpty()) {
            destinataires.prevenir(ActeurCampagne.DPD, exercice.getId(), moi(), "PPA au-delà du CDMT",
                    fiche.libelle() + " dépasse son CDMT " + exercice.getAnnee() + " : "
                            + String.join(", ", depassements) + ".");
        }
        return fiche;
    }

    /**
     * Le programme n'a rien à budgétiser : une activité sans tâche ne se chiffre
     * pas, et l'étape attendait alors son PPA sans fin (#278). La déclaration
     * vaut transmission ; un renvoi rouvre la saisie.
     */
    @Transactional
    public PropositionBudgetOutput declarerSansObjet(DeclarerSansObjetInput input) {
        utilsService.hasPermission(Permissions.PROGRAMMER_BUDGET);
        PropositionInput designee = input.proposition();
        if (designee.type() != TypeProposition.PPA) {
            throw new RequeteInvalideException("SANS_OBJET_RESERVE_AU_PPA",
                    "Seul le PPA d'un programme se déclare sans objet : une unité transmet toujours son avant-projet.");
        }
        ExerciceBudgetaireEntity exercice = enCours.ouverte(designee.annee());
        exigerAuteur(designee);
        if (projetValide(exercice)) {
            throw new ConflitMetierException("PROJET_VALIDE", PROJET_VALIDE);
        }
        PropositionEntity proposition = trouverOuCreer(exercice, designee);
        proposition.getCircuit().exigerBrouillon("Cette proposition");
        if (!ligneRepository.findByPropositionIdIn(List.of(proposition.getId())).isEmpty()) {
            throw new ConflitMetierException("PROPOSITION_CHIFFREE",
                    "Ce PPA a des lignes : supprimez-les avant de le déclarer sans objet, ou transmettez-le.");
        }
        proposition.setSansObjetMotif(texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE",
                "Indiquez pourquoi le programme n'a rien à budgétiser, en 1 000 caractères au plus."));
        proposition.getCircuit().soumettre(moi(), horloge.instant());
        propositionRepository.saveAndFlush(proposition);
        avancement.changee(exercice.getId(), TypeProposition.PPA);
        PropositionBudgetOutput fiche = fiche(exercice, designee);
        destinataires.prevenir(ActeurCampagne.GROUPE_DE_TRAVAIL, exercice.getId(), moi(), "PPA déclaré sans objet",
                fiche.libelle() + " n'a rien à budgétiser pour " + exercice.getAnnee() + " : "
                        + proposition.getSansObjetMotif());
        return fiche;
    }

    @Transactional
    public PropositionBudgetOutput renvoyerProposition(RenvoyerPropositionInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        PropositionInput designee = input.proposition();
        ExerciceBudgetaireEntity exercice = enCours.ouverte(designee.annee());
        if (!peutRenvoyer(exercice)) {
            throw new AccesRefuseException(
                    "Seuls le bureau du groupe de travail et le Service du Budget renvoient une proposition.");
        }
        PropositionEntity proposition = propositionRepository.trouver(exercice.getId(), designee.type(),
                designee.objetId()).orElseThrow(() -> new RessourceIntrouvableException("Cette proposition n'existe pas."));
        if (projetValide(exercice)) {
            throw new ConflitMetierException("PROJET_VALIDE", PROJET_VALIDE);
        }
        String auteur = proposition.getCircuit().getSoumisPar();
        proposition.getCircuit().renvoyer(texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif du renvoi."),
                "Cette proposition");
        proposition.setSansObjetMotif(null);
        propositionRepository.saveAndFlush(proposition);
        avancement.changee(exercice.getId(), designee.type());
        destinataires.prevenir(DestinatairesBudget.compte(auteur), moi(), "Propositions " + exercice.getAnnee()
                + " à revoir", proposition.getCircuit().getMotifRenvoi());
        return fiche(exercice, designee);
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    /** La proposition de l'auteur, créée à la première saisie. */
    private PropositionEntity aSaisir(ExerciceBudgetaireEntity exercice, PropositionInput input) {
        utilsService.hasPermission(permission(input.type()));
        exigerAuteur(input);
        exigerSaisieOuverte(exercice, input);
        PropositionEntity proposition = trouverOuCreer(exercice, input);
        proposition.getCircuit().exigerBrouillon("Cette proposition");
        return proposition;
    }

    private PropositionEntity trouverOuCreer(ExerciceBudgetaireEntity exercice, PropositionInput input) {
        return propositionRepository.trouver(exercice.getId(), input.type(), input.objetId())
                .orElseGet(() -> propositionRepository.saveAndFlush(PropositionEntity.builder().id(UUID.randomUUID())
                        .exerciceId(exercice.getId()).type(input.type())
                        .programmeId(input.type() == TypeProposition.PPA ? input.objetId() : null)
                        .structureId(input.type() == TypeProposition.PPA ? null : input.objetId()).build()));
    }

    private void exigerSaisieOuverte(ExerciceBudgetaireEntity exercice, PropositionInput input) {
        String blocage = blocage(exercice, input);
        if (blocage != null) {
            throw new ConflitMetierException("SAISIE_FERMEE", blocage);
        }
    }

    private static Permissions permission(TypeProposition type) {
        return type == TypeProposition.PPA ? Permissions.PROGRAMMER_BUDGET : Permissions.PREPARER_BUDGET_AVANT_PROJET;
    }

    private void exigerAuteur(PropositionInput input) {
        if (input.type() == TypeProposition.PPA) {
            programmes.exigerChef(programmes.programme(input.objetId()));
        } else {
            structure(input.objetId());
            perimetre.exigerAcces(input.objetId(), "Cet avant-projet");
        }
    }

    private boolean prepare(TypeProposition type, UUID objetId) {
        return utilsService.detientUnePermission(permission(type)) && (type == TypeProposition.PPA
                ? programmes.estLeChef(programmes.programme(objetId)) : perimetre.courant().couvre(objetId));
    }

    private void exigerLecture(ExerciceBudgetaireEntity exercice, PropositionInput input) {
        boolean sienne = input.type() == TypeProposition.PPA
                ? programmes.estLeChef(programmes.programme(input.objetId()))
                : perimetre.courant().couvre(structure(input.objetId()).getId());
        if (!sienne) {
            groupe.exigerVueDuProjet(exercice.getId());
        }
    }

    private StructureBudgetaireEntity structure(UUID id) {
        return Optional.ofNullable(dimensions.lire().structures().get(id))
                .orElseThrow(() -> new RessourceIntrouvableException("Cette structure n'existe pas."));
    }

    /** Un PPA se chiffre d'après le projet de performance, donc une fois celui-ci validé (US-BUD-507). */
    private String blocage(ExerciceBudgetaireEntity exercice, PropositionInput input) {
        if (!enCours.estOuverte(exercice)) {
            return "La campagne " + exercice.getAnnee() + " ne reçoit pas de propositions.";
        }
        if (projetValide(exercice)) {
            return PROJET_VALIDE;
        }
        boolean attendPerformance = input.type() == TypeProposition.PPA && performanceRepository
                .findByExerciceIdAndProgrammeId(exercice.getId(), input.objetId())
                .filter(p -> p.getCircuit().valide()).isEmpty();
        return attendPerformance ? "Le groupe de travail doit d'abord valider le projet de performance du programme." : null;
    }

    /** Règles d'une ligne du budget, plus celles de la proposition. */
    private void controler(ExerciceBudgetaireEntity exercice, PropositionEntity proposition, LigneProposeeInput input,
                           UUID structureId) {
        Constats constats = new Constats();
        lignesBudget.controlerCreation(new CreerLigneInput(exercice.getId(), structureId, input.elementId(),
                input.natureId(), input.sourceId(), input.montant()), constats);
        constats.liste().stream().findFirst().ifPresent(c -> {
            throw new RequeteInvalideException(c.code(), c.message(), Map.of("champ", String.valueOf(c.champ())));
        });
        Noms noms = dimensions.lire();
        if (proposition.getType() == TypeProposition.PPA) {
            ElementProgrammatiqueEntity element = noms.element(input.elementId());
            if (!proposition.getProgrammeId().equals(noms.nomenclature().programmeDe(element.getId()))) {
                throw new RequeteInvalideException("ELEMENT_HORS_PROGRAMME",
                        "L'élément " + element.getCode() + " n'est pas dans votre programme.");
            }
            if (element.getNiveau() != NiveauProgrammatique.TACHE) {
                throw new RequeteInvalideException("ELEMENT_PAS_TACHE", "Déclinez d'abord l'activité " + element.getCode()
                        + " en tâches : le PPA se chiffre par tâche.");
            }
            if (!noms.depense(input.natureId())) {
                throw new RequeteInvalideException("NATURE_DE_RECETTE", "Une tâche se chiffre en dépenses.");
            }
        } else if (input.volet() == null || !input.volet().accepte(noms.nature(input.natureId()))) {
            throw new RequeteInvalideException("VOLET_INCOHERENT", "La nature " + noms.nature(input.natureId()).getCode()
                    + " ne va pas dans ce volet.");
        }
    }

    private PropositionLigneEntity ligne(PropositionEntity proposition, UUID ligneId) {
        return ligneRepository.findById(ligneId).filter(l -> l.getPropositionId().equals(proposition.getId()))
                .orElseThrow(() -> new RessourceIntrouvableException("Cette ligne n'existe pas."));
    }

    /** Rien de ce qu'on saisirait encore n'entrerait au budget ; un refus du DG rouvre les propositions. */
    private boolean projetValide(ExerciceBudgetaireEntity exercice) {
        return projetRepository.existsByExerciceIdAndEtatIn(exercice.getId(),
                List.of(EtatProjet.VALIDE_GROUPE, EtatProjet.VALIDE_DG));
    }

    private boolean peutRenvoyer(ExerciceBudgetaireEntity exercice) {
        return groupe.estAuBureau(exercice.getId())
                || utilsService.detientUnePermission(Permissions.CONSOLIDER_BUDGET_PROJET);
    }

    // ─── Sorties ────────────────────────────────────────────────────────────

    private PropositionBudgetOutput fiche(ExerciceBudgetaireEntity exercice, PropositionInput input) {
        Noms noms = dimensions.lire();
        Optional<PropositionEntity> saisie = propositionRepository.trouver(exercice.getId(), input.type(),
                input.objetId());
        List<PropositionLigneEntity> lignes = saisie.map(p -> ligneRepository.findByPropositionIdIn(List.of(p.getId())))
                .orElse(List.of());
        CircuitDossier circuit = saisie.map(PropositionEntity::getCircuit).orElseGet(CircuitDossier::new);
        boolean auteur = prepare(input.type(), input.objetId());
        String blocage = blocage(exercice, input);
        boolean ouverte = blocage == null && circuit.brouillon();
        ElementProgrammatiqueEntity programme = input.type() == TypeProposition.PPA ? noms.element(input.objetId()) : null;
        return new PropositionBudgetOutput(exercice.getAnnee(), input.type(), input.objetId(),
                programme == null ? noms.structure(input.objetId()) : programme.getCode() + " — " + programme.getLibelle(),
                programmes.dossier(circuit), lignes.stream().map(l -> sortie(l, noms))
                .sorted(Comparator.comparing(LigneProposeeOutput::volet).thenComparing(LigneProposeeOutput::structure)
                        .thenComparing(LigneProposeeOutput::elementCode).thenComparing(LigneProposeeOutput::natureCode))
                .toList(), total(lignes, noms, true), total(lignes, noms, false),
                programme == null ? List.of() : activites(exercice, programme, lignes, noms),
                saisie.map(p -> pieces.parObjet(List.of(p.getId())).getOrDefault(p.getId(), List.of())).orElse(List.of()),
                auteur && circuit.brouillon() ? blocage : null, auteur && ouverte,
                auteur && ouverte && !lignes.isEmpty() && (programme != null
                        || utilsService.detientUnePermission(Permissions.TRANSMETTRE_BUDGET_AVANT_PROJET)),
                circuit.soumis() && enCours.estOuverte(exercice) && !projetValide(exercice) && peutRenvoyer(exercice),
                auteur && programme != null && circuit.brouillon() && lignes.isEmpty() && enCours.estOuverte(exercice)
                        && !projetValide(exercice), saisie.map(PropositionEntity::getSansObjetMotif).orElse(null));
    }

    /** Budgétisé de chaque activité en regard de son CDMT (US-BUD-507). */
    private List<ActiviteBudgetisee> activites(ExerciceBudgetaireEntity exercice, ElementProgrammatiqueEntity programme,
                                               List<PropositionLigneEntity> lignes, Noms noms) {
        Map<UUID, Long> budgetise = new HashMap<>();
        lignes.forEach(l -> budgetise.merge(noms.nomenclature().ascendant(l.getElementId(),
                NiveauProgrammatique.ACTIVITE), l.getMontant(), Long::sum));
        Map<UUID, Long> cdmt = performances.plafondsDesActivites(exercice, programme.getId());
        return Stream.concat(cdmt.keySet().stream(), budgetise.keySet().stream()).distinct().map(id -> {
            long prevu = cdmt.getOrDefault(id, 0L);
            long chiffre = budgetise.getOrDefault(id, 0L);
            return new ActiviteBudgetisee(id, noms.element(id).getCode(), noms.element(id).getLibelle(), prevu, chiffre,
                    Math.max(0, chiffre - prevu));
        }).sorted(Comparator.comparing(ActiviteBudgetisee::code)).toList();
    }

    private static PropositionResumeOutput resume(TypeProposition type, UUID objetId, String libelle,
                                                  PropositionEntity p, Map<UUID, List<PropositionLigneEntity>> lignes,
                                                  Noms noms, boolean mien) {
        List<PropositionLigneEntity> siennes = p == null ? List.of() : lignes.getOrDefault(p.getId(), List.of());
        return new PropositionResumeOutput(type, objetId, libelle, p == null ? null : p.getCircuit().getEtat(),
                p == null ? null : p.getCircuit().getMotifRenvoi(), p == null || p.getCircuit().brouillon() ? null
                : p.getCircuit().getSoumisLe(), total(siennes, noms, true), total(siennes, noms, false), mien,
                p == null ? null : p.getSansObjetMotif());
    }

    private static long total(List<PropositionLigneEntity> lignes, Noms noms, boolean depenses) {
        return lignes.stream().filter(l -> noms.depense(l.getNatureId()) == depenses)
                .mapToLong(PropositionLigneEntity::getMontant).sum();
    }

    private static LigneProposeeOutput sortie(PropositionLigneEntity l, Noms noms) {
        ElementProgrammatiqueEntity e = noms.element(l.getElementId());
        NatureBudgetaireEntity n = noms.nature(l.getNatureId());
        return new LigneProposeeOutput(l.getId(), l.getVolet(), l.getVolet().libelle(), l.getStructureId(),
                noms.structure(l.getStructureId()), e.getId(), e.getCode(), e.getLibelle(), n.getId(), n.getCode(),
                n.getLibelle(), n.getSens(), l.getSourceId(), noms.source(l.getSourceId()), l.getMontant(),
                l.getJustification(), l.getCreditPrecedent(), l.getEngagePrecedent(), l.getRealisePrecedent());
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
