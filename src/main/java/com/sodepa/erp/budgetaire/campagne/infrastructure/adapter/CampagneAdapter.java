package com.sodepa.erp.budgetaire.campagne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtatActe;
import com.sodepa.erp.budgetaire.campagne.application.EtatEtape;
import com.sodepa.erp.budgetaire.campagne.application.ObjetPiece;
import com.sodepa.erp.budgetaire.campagne.application.inputs.DeposerLivrableInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.EtapeInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.ModifierEcheanceInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.MotifCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.OuvrirCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.PieceCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.RedigerLettreInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneResumeOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.EtapeCampagneOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.PieceCampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.CampagneEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.EtapeCampagneEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.CampagneRepository;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.EtapeCampagneRepository;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.ProgrammesCampagne;
import com.sodepa.erp.share.UtilsService;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Campagne de préparation du budget : ouverture, lettre-circulaire et
 * chronogramme (US-BUD-501, US-BUD-502).
 *
 * <p>
 * La DPD prépare, le Directeur Général signe. La signature diffuse la lettre
 * aux chefs de programme et aux chefs d'unité, et ouvre les travaux.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CampagneAdapter {

    private final CampagneRepository campagneRepository;
    private final EtapeCampagneRepository etapeRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final CampagneEnCours enCours;
    private final ChronogrammeCampagne chronogramme;
    private final DestinatairesCampagne destinataires;
    private final PiecesCampagne pieces;
    private final ActesCampagne actes;
    private final MembresGroupe groupe;
    private final ProgrammesCampagne programmes;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional
    public CampagneOutput ouvrirCampagne(OuvrirCampagneInput input) {
        utilsService.hasPermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        ExerciceBudgetaireEntity exercice = exerciceRepository.findByAnnee(input.annee())
                .orElseThrow(() -> new ConflitMetierException("EXERCICE_INTROUVABLE", "Le Service du Budget doit d'abord "
                        + "créer l'exercice " + input.annee() + "."));
        CampagneEnCours.exigerEnPreparation(exercice);
        if (input.circulaireRecueLe() == null || input.circulaireRecueLe().isAfter(LocalDate.now(horloge))) {
            throw new RequeteInvalideException("DATE_CIRCULAIRE", "Indiquez la date à laquelle la circulaire a été reçue.");
        }
        String reference = texte(input.circulaireReference(), 100, "REFERENCE_OBLIGATOIRE",
                "Indiquez la référence de la circulaire.");
        if (campagneRepository.findByExerciceId(exercice.getId()).isPresent()) {
            throw dejaOuverte(input.annee());
        }
        CampagneEntity campagne = CampagneEntity.builder().id(UUID.randomUUID()).exerciceId(exercice.getId())
                .circulaireReference(reference).circulaireRecueLe(input.circulaireRecueLe())
                .orientations(facultatif(input.orientations()))
                .lettre(ActesCampagne.modeleLettre(input.annee(), reference, input.circulaireRecueLe()))
                .etat(EtatActe.EN_PREPARATION).ouvertePar(moi()).ouverteLe(horloge.instant()).build();
        try {
            campagneRepository.saveAndFlush(campagne);
        } catch (DataIntegrityViolationException e) {
            throw dejaOuverte(input.annee());
        }
        etapeRepository.saveAllAndFlush(ChronogrammeCampagne.proposer(campagne.getId(), input.circulaireRecueLe()));
        log.info("Campagne budgétaire {} ouverte.", input.annee());
        return fiche(exercice, campagne);
    }

    @Transactional(readOnly = true)
    public List<CampagneResumeOutput> listerCampagnes() {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        Map<UUID, ExerciceBudgetaireEntity> exercices = exerciceRepository.findAll().stream()
                .collect(Collectors.toMap(ExerciceBudgetaireEntity::getId, Function.identity()));
        return campagneRepository.findAll().stream().map(c -> {
            CampagneOutput fiche = fiche(exercices.get(c.getExerciceId()), c);
            return new CampagneResumeOutput(fiche.annee(), c.getEtat(), fiche.faites(), fiche.enRetard(),
                    fiche.etapes().stream().filter(e -> e.etat() != EtatEtape.FAITE).findFirst().orElse(null));
        }).sorted(Comparator.comparing(CampagneResumeOutput::annee).reversed()).toList();
    }

    @Transactional(readOnly = true)
    public CampagneOutput consulterCampagne(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        return fiche(enCours.exercice(annee), enCours.campagne(annee));
    }

    // ─── Lettre-circulaire ──────────────────────────────────────────────────

    @Transactional
    public CampagneOutput redigerLettre(RedigerLettreInput input) {
        utilsService.hasPermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        CampagneEntity campagne = aRediger(input.annee());
        campagne.setLettre(texte(input.lettre(), 8000, "LETTRE_OBLIGATOIRE", "Rédigez la lettre-circulaire."));
        campagne.setOrientations(facultatif(input.orientations()));
        return enregistrer(input.annee(), campagne);
    }

    @Transactional
    public CampagneOutput soumettreLettre(Integer annee) {
        utilsService.hasPermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        CampagneEntity campagne = aRediger(annee);
        campagne.setEtat(EtatActe.A_SIGNER);
        campagne.setSoumisePar(moi());
        campagne.setSoumiseLe(horloge.instant());
        campagne.setMotifRefus(null);
        chronogramme.faite(campagne.getExerciceId(), EtapeCampagne.LETTRE_CIRCULAIRE);
        destinataires.prevenir(ActeurCampagne.DIRECTION_GENERALE, campagne.getExerciceId(), moi(),
                "Lettre-circulaire à signer", "La lettre-circulaire du budget " + annee + " attend votre signature.");
        return enregistrer(annee, campagne);
    }

    /** Archive la lettre signée et la diffuse : les travaux de la campagne sont ouverts. */
    @Transactional
    public CampagneOutput signerLettre(Integer annee) {
        utilsService.hasPermission(Permissions.SIGNER_BUDGET_CAMPAGNE);
        CampagneEntity campagne = aSigner(annee);
        CampagneEnCours.exigerEnPreparation(enCours.exercice(annee));
        campagne.setEtat(EtatActe.SIGNE);
        campagne.setSigneePar(moi());
        campagne.setSigneeLe(horloge.instant());
        campagne.setLettreDocumentId(pieces.archiverActe(campagne.getId(), nomLettre(annee), editer(annee, campagne),
                "Lettre-circulaire du budget " + annee));
        chronogramme.faite(campagne.getExerciceId(), EtapeCampagne.SIGNATURE_LETTRE);
        chronogramme.faite(campagne.getExerciceId(), EtapeCampagne.DIFFUSION_LETTRE);
        Set<UUID> concernes = destinataires.comptes(ActeurCampagne.CHEFS_DE_PROGRAMME, campagne.getExerciceId());
        concernes.addAll(destinataires.comptes(ActeurCampagne.UNITES, campagne.getExerciceId()));
        concernes.addAll(destinataires.comptes(ActeurCampagne.DPD, campagne.getExerciceId()));
        destinataires.prevenir(concernes, moi(), "Budget " + annee + " : lettre-circulaire",
                "La préparation du budget " + annee + " est lancée : la lettre-circulaire et son chronogramme sont dans "
                        + "la campagne.");
        log.info("Lettre-circulaire du budget {} signée, {} compte(s) prévenu(s).", annee, concernes.size());
        return enregistrer(annee, campagne);
    }

    @Transactional
    public CampagneOutput refuserLettre(MotifCampagneInput input) {
        utilsService.hasPermission(Permissions.SIGNER_BUDGET_CAMPAGNE);
        CampagneEntity campagne = aSigner(input.annee());
        campagne.setMotifRefus(texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif."));
        campagne.setEtat(EtatActe.EN_PREPARATION);
        chronogramme.aRefaire(campagne.getExerciceId(), EtapeCampagne.LETTRE_CIRCULAIRE);
        destinataires.prevenir(DestinatairesBudget.compte(campagne.getSoumisePar()), moi(),
                "Lettre-circulaire à revoir", campagne.getMotifRefus());
        return enregistrer(input.annee(), campagne);
    }

    /** La lettre archivée si elle est signée, un projet sinon. */
    @Transactional(readOnly = true)
    public FichierExport editerLettre(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        CampagneEntity campagne = enCours.campagne(annee);
        return campagne.getLettreDocumentId() != null ? pieces.lire(campagne.getLettreDocumentId())
                : new FichierExport(nomLettre(annee), "application/pdf", editer(annee, campagne));
    }

    // ─── Chronogramme ───────────────────────────────────────────────────────

    /** Par la DPD, ou par le DG quand il valide le chronogramme (étape 7). */
    @Transactional
    public CampagneOutput modifierEcheance(ModifierEcheanceInput input) {
        exigerPilotage();
        CampagneEntity campagne = enCours.campagne(input.annee());
        List<EtapeCampagneEntity> etapes = etapeRepository.findByCampagneIdOrderByNumero(campagne.getId());
        EtapeCampagneEntity etape = etape(etapes, input.numero());
        if (input.echeance() == null) {
            throw new RequeteInvalideException("ECHEANCE_OBLIGATOIRE", "Indiquez la nouvelle échéance.");
        }
        if (etape.getFaiteLe() != null) {
            throw new ConflitMetierException("ETAPE_FAITE", "Cette étape est faite : son échéance ne change plus.");
        }
        ChronogrammeCampagne.deplacer(campagne, etapes, input.numero(), input.echeance());
        etapeRepository.saveAllAndFlush(etapes);
        return fiche(enCours.exercice(input.annee()), campagne);
    }

    /** Un document, ou une observation qui dit ce qui a été fait ; d'autres pièces peuvent suivre. */
    @Transactional
    public CampagneOutput deposerLivrable(DeposerLivrableInput input) {
        utilsService.hasPermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        CampagneEntity campagne = signee(input.annee());
        EtapeCampagneEntity etape = etape(etapeRepository.findByCampagneIdOrderByNumero(campagne.getId()),
                input.numero());
        String observation = facultatif(input.observation());
        boolean document = input.document() != null && !input.document().isEmpty();
        if (!document && observation == null) {
            throw new RequeteInvalideException("LIVRABLE_OBLIGATOIRE",
                    "Joignez le livrable, ou dites en observation ce qui a été fait.");
        }
        if (!document && etape.etape().pieceObligatoire() && etape.getFaiteLe() == null) {
            throw new RequeteInvalideException("PIECE_OBLIGATOIRE",
                    "Joignez le rapport : cette étape n'est faite que sur pièce.");
        }
        if (document) {
            pieces.deposer(campagne.getExerciceId(), ObjetPiece.ETAPE, etape.getId(), input.document(),
                    "Budget " + input.annee() + ", étape " + etape.getNumero() + " : " + etape.etape().livrable());
        }
        if (etape.getFaiteLe() == null) {
            chronogramme.marquer(etape, observation);
        } else if (observation != null) {
            etape.setObservation(observation);
        }
        return enregistrer(input.annee(), campagne);
    }

    @Transactional
    public CampagneOutput rouvrirEtape(EtapeInput input) {
        utilsService.hasPermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        CampagneEntity campagne = signee(input.annee());
        EtapeCampagneEntity etape = etape(etapeRepository.findByCampagneIdOrderByNumero(campagne.getId()),
                input.numero());
        if (etape.getFaiteLe() == null) {
            throw new ConflitMetierException("ETAPE_NON_FAITE", "Cette étape n'est pas marquée faite.");
        }
        chronogramme.rouvrir(etape);
        return enregistrer(input.annee(), campagne);
    }

    @Transactional(readOnly = true)
    public FichierExport telechargerPiece(PieceCampagneInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        return pieces.lire(pieces.trouver(enCours.exercice(input.annee()).getId(), input.pieceId()).getDocumentId());
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    private void exigerPilotage() {
        if (!utilsService.detientUnePermission(Permissions.SIGNER_BUDGET_CAMPAGNE)) {
            utilsService.hasPermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        }
    }

    private CampagneEntity aRediger(Integer annee) {
        CampagneEntity campagne = enCours.campagne(annee);
        if (campagne.getEtat() != EtatActe.EN_PREPARATION) {
            throw new ConflitMetierException("LETTRE_FIGEE", campagne.getEtat() == EtatActe.SIGNE
                    ? "La lettre-circulaire est signée : elle ne change plus."
                    : "La lettre-circulaire attend la signature du Directeur Général.");
        }
        return campagne;
    }

    private CampagneEntity aSigner(Integer annee) {
        CampagneEntity campagne = enCours.campagne(annee);
        if (campagne.getEtat() != EtatActe.A_SIGNER) {
            throw new ConflitMetierException("LETTRE_NON_SOUMISE", "Aucune lettre-circulaire n'attend votre signature.");
        }
        if (moi().equals(campagne.getSoumisePar())) {
            throw new ConflitMetierException("DECISION_PAR_LE_DEMANDEUR",
                    "Vous avez présenté cette lettre : une autre personne la signe.");
        }
        return campagne;
    }

    private CampagneEntity signee(Integer annee) {
        CampagneEntity campagne = enCours.campagne(annee);
        if (campagne.getEtat() != EtatActe.SIGNE) {
            throw new ConflitMetierException("CAMPAGNE_NON_OUVERTE",
                    "La campagne " + annee + " commence à la signature de sa lettre-circulaire.");
        }
        return campagne;
    }

    private static EtapeCampagneEntity etape(List<EtapeCampagneEntity> etapes, int numero) {
        return etapes.stream().filter(e -> e.getNumero() == numero).findFirst()
                .orElseThrow(() -> new RessourceIntrouvableException("La procédure n'a pas d'étape " + numero + "."));
    }

    private static ConflitMetierException dejaOuverte(int annee) {
        return new ConflitMetierException("CAMPAGNE_OUVERTE", "La campagne " + annee + " est déjà ouverte.");
    }

    // ─── Sorties ────────────────────────────────────────────────────────────

    private CampagneOutput enregistrer(Integer annee, CampagneEntity campagne) {
        campagneRepository.saveAndFlush(campagne);
        return fiche(enCours.exercice(annee), campagne);
    }

    private CampagneOutput fiche(ExerciceBudgetaireEntity exercice, CampagneEntity c) {
        List<EtapeCampagneEntity> etapes = etapeRepository.findByCampagneIdOrderByNumero(c.getId());
        NomsActeurs noms = circuit.noms(Stream.concat(Stream.of(c.getOuvertePar(), c.getSoumisePar(), c.getSigneePar()),
                etapes.stream().map(EtapeCampagneEntity::getFaitePar)));
        Map<UUID, List<PieceCampagneOutput>> deposees = pieces.parObjet(etapes.stream()
                .map(EtapeCampagneEntity::getId).toList());
        LocalDate aujourdhui = LocalDate.now(horloge);
        List<EtapeCampagneOutput> sorties = new ArrayList<>();
        EtapeCampagneEntity precedente = null;
        for (EtapeCampagneEntity e : etapes) {
            sorties.add(new EtapeCampagneOutput(e.getNumero(), e.etape().libelle(), e.etape().responsables(),
                    e.etape().livrable(), e.getDelai(), e.getEcheance(),
                    ChronogrammeCampagne.etat(e, precedente, aujourdhui), e.getFaiteLe(), noms.de(e.getFaitePar()),
                    e.getObservation(), e.getRelanceeLe(), deposees.getOrDefault(e.getId(), List.of()),
                    e.etape().pieceObligatoire()));
            precedente = e;
        }
        boolean prepare = utilsService.detientUnePermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        boolean signe = utilsService.detientUnePermission(Permissions.SIGNER_BUDGET_CAMPAGNE);
        return new CampagneOutput(c.getId(), exercice.getAnnee(), c.getEtat(), exercice.getEtat(),
                c.getCirculaireReference(), c.getCirculaireRecueLe(), c.getOrientations(), c.getLettre(),
                c.getMotifRefus(), noms.de(c.getOuvertePar()), c.getOuverteLe(), noms.de(c.getSoumisePar()),
                c.getSoumiseLe(), noms.de(c.getSigneePar()), c.getSigneeLe(), compter(sorties, EtatEtape.FAITE),
                compter(sorties, EtatEtape.EN_RETARD), sorties, prepare && c.getEtat() == EtatActe.EN_PREPARATION,
                signe && c.getEtat() == EtatActe.A_SIGNER && !moi().equals(c.getSoumisePar()),
                prepare && c.getEtat() == EtatActe.SIGNE, groupe.voitToutLeProjet(exercice.getId())
                || programmes.estChefDeProgramme());
    }

    private static int compter(List<EtapeCampagneOutput> etapes, EtatEtape etat) {
        return (int) etapes.stream().filter(e -> e.etat() == etat).count();
    }

    private byte[] editer(Integer annee, CampagneEntity campagne) {
        return actes.lettre(annee, campagne, etapeRepository.findByCampagneIdOrderByNumero(campagne.getId()),
                circuit.noms(Stream.of(campagne.getSigneePar()).filter(Objects::nonNull)).de(campagne.getSigneePar()));
    }

    private static String nomLettre(Integer annee) {
        return "lettre-circulaire-budget-" + annee + ".pdf";
    }

    private static String facultatif(String valeur) {
        return valeur == null || valeur.isBlank() ? null : valeur.strip();
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
