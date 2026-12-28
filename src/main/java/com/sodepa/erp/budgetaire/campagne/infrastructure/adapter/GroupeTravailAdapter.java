package com.sodepa.erp.budgetaire.campagne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.BudgetaireConfiguration;
import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtatActe;
import com.sodepa.erp.budgetaire.campagne.application.ObjetPiece;
import com.sodepa.erp.budgetaire.campagne.application.RoleMembre;
import com.sodepa.erp.budgetaire.campagne.application.TypeReunion;
import com.sodepa.erp.budgetaire.campagne.application.inputs.ConvoquerReunionInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.MotifCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.PreparerGroupeInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.SignerGroupeInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.TenirReunionInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.GroupeTravailOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.MembreOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.PieceCampagneOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.ReunionOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.GroupeTravailEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.MembreGroupe;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.PresenceReunion;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.ReunionGroupeEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.GroupeTravailRepository;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.ReunionGroupeRepository;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.DestinatairesBudget;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DerogationPermissionEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDerogation;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashSet;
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
 * Groupe de travail de la campagne : décision, membres et réunions
 * (US-BUD-503).
 *
 * <p>
 * La décision signée donne ses droits à chaque membre par une dérogation, qui
 * porte le numéro de la décision et finit avec la campagne : aucun profil à
 * attribuer, rien à retirer ensuite. Les décisions du groupe (validation des
 * CDMT, arbitrages) se contrôlent sur l'appartenance, par {@link MembresGroupe}.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GroupeTravailAdapter {

    /** Le budget est exécutoire au plus tard à la fin du premier trimestre. */
    private static final int MOIS_APRES_OUVERTURE = 3;
    private static final DateTimeFormatter JOUR_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy à HH:mm")
            .withZone(BudgetaireConfiguration.FUSEAU_SODEPA);

    private final GroupeTravailRepository groupeRepository;
    private final ReunionGroupeRepository reunionRepository;
    private final UserRepository compteRepository;
    private final DerogationPermissionRepository derogationRepository;
    private final CampagneEnCours enCours;
    private final ChronogrammeCampagne chronogramme;
    private final DestinatairesCampagne destinataires;
    private final PiecesCampagne pieces;
    private final ActesCampagne actes;
    private final MembresGroupe appartenance;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional(readOnly = true)
    public GroupeTravailOutput consulterGroupe(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        enCours.campagne(annee);
        return fiche(enCours.exercice(annee));
    }

    /** Compose le groupe ; après signature, une nouvelle décision remplace la première quand elle est signée à son tour. */
    @Transactional
    public GroupeTravailOutput preparerGroupe(PreparerGroupeInput input) {
        utilsService.hasPermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        List<MembreGroupe> membres = controler(input.membres());
        GroupeTravailEntity groupe = groupeRepository.findByExerciceId(exercice.getId())
                .orElseGet(() -> GroupeTravailEntity.builder().id(UUID.randomUUID()).exerciceId(exercice.getId()).build());
        if (groupe.getEtat() == EtatActe.A_SIGNER) {
            throw new ConflitMetierException("GROUPE_A_SIGNER", "La décision attend la signature du Directeur Général.");
        }
        groupe.setEtat(EtatActe.EN_PREPARATION);
        groupe.getMembres().clear();
        groupe.getMembres().addAll(membres);
        groupe.setPreparePar(moi());
        groupe.setPrepareLe(horloge.instant());
        groupe.setSigneLe(null);
        groupe.setSignePar(null);
        groupe.setDecisionDocumentId(null);
        return enregistrer(exercice, groupe);
    }

    @Transactional
    public GroupeTravailOutput soumettreGroupe(Integer annee) {
        utilsService.hasPermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(annee);
        GroupeTravailEntity groupe = groupe(exercice, EtatActe.EN_PREPARATION,
                "Composez d'abord le groupe de travail.");
        groupe.setEtat(EtatActe.A_SIGNER);
        groupe.setSoumisPar(moi());
        groupe.setSoumisLe(horloge.instant());
        groupe.setMotifRefus(null);
        chronogramme.faite(exercice.getId(), EtapeCampagne.PROJET_DECISION_GROUPE);
        destinataires.prevenir(ActeurCampagne.DIRECTION_GENERALE, exercice.getId(), moi(),
                "Décision du groupe de travail à signer",
                "La décision créant le groupe de travail du budget " + annee + " attend votre signature.");
        return enregistrer(exercice, groupe);
    }

    @Transactional
    public GroupeTravailOutput signerGroupe(SignerGroupeInput input) {
        utilsService.hasPermission(Permissions.SIGNER_BUDGET_CAMPAGNE);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        GroupeTravailEntity groupe = aSigner(exercice);
        String ancienne = groupe.getDecisionReference();
        groupe.setDecisionReference(texte(input.reference(), 50, "REFERENCE_OBLIGATOIRE",
                "Indiquez le numéro de la décision."));
        groupe.setEtat(EtatActe.SIGNE);
        groupe.setSignePar(moi());
        groupe.setSigneLe(horloge.instant());
        groupe.setDecisionDocumentId(pieces.archiverActe(groupe.getId(), nomDecision(exercice),
                editer(exercice, groupe), "Groupe de travail du budget " + exercice.getAnnee()));
        donnerLesDroits(exercice, groupe, ancienne);
        chronogramme.faite(exercice.getId(), EtapeCampagne.SIGNATURE_DECISION_GROUPE);
        destinataires.prevenir(comptes(groupe), moi(), "Groupe de travail du budget " + exercice.getAnnee(),
                "La décision n° " + groupe.getDecisionReference() + " vous désigne membre du groupe de travail.");
        return enregistrer(exercice, groupe);
    }

    @Transactional
    public GroupeTravailOutput refuserGroupe(MotifCampagneInput input) {
        utilsService.hasPermission(Permissions.SIGNER_BUDGET_CAMPAGNE);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        GroupeTravailEntity groupe = aSigner(exercice);
        groupe.setMotifRefus(texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif."));
        groupe.setEtat(EtatActe.EN_PREPARATION);
        chronogramme.aRefaire(exercice.getId(), EtapeCampagne.PROJET_DECISION_GROUPE);
        destinataires.prevenir(DestinatairesBudget.compte(groupe.getSoumisPar()), moi(),
                "Décision du groupe de travail à revoir", groupe.getMotifRefus());
        return enregistrer(exercice, groupe);
    }

    @Transactional(readOnly = true)
    public FichierExport editerDecision(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.exercice(annee);
        GroupeTravailEntity groupe = groupeRepository.findByExerciceId(exercice.getId())
                .orElseThrow(() -> new RessourceIntrouvableException("Le groupe de travail n'est pas encore composé."));
        return groupe.getDecisionDocumentId() != null ? pieces.lire(groupe.getDecisionDocumentId())
                : new FichierExport(nomDecision(exercice), "application/pdf", editer(exercice, groupe));
    }

    // ─── Réunions ───────────────────────────────────────────────────────────

    @Transactional
    public GroupeTravailOutput convoquerReunion(ConvoquerReunionInput input) {
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        exigerSecretariat(exercice);
        GroupeTravailEntity groupe = groupe(exercice, EtatActe.SIGNE,
                "Le groupe se réunit une fois sa décision signée.");
        ReunionGroupeEntity reunion = reunionRepository.saveAndFlush(ReunionGroupeEntity.builder().id(UUID.randomUUID())
                .groupeId(groupe.getId()).type(input.type())
                .objet(texte(input.objet(), 255, "OBJET_OBLIGATOIRE", "Indiquez l'objet de la réunion."))
                .prevueLe(input.prevueLe()).lieu(texte(input.lieu(), 255, "LIEU_OBLIGATOIRE", "Indiquez le lieu."))
                .ordreDuJour(input.ordreDuJour() == null || input.ordreDuJour().isBlank() ? null
                        : input.ordreDuJour().strip())
                .convoqueePar(moi()).convoqueeLe(horloge.instant()).build());
        if (input.type() == TypeReunion.CONCERTATION) {
            chronogramme.faite(exercice.getId(), EtapeCampagne.CONVOCATION);
        }
        destinataires.prevenir(comptes(groupe), moi(), "Convocation : " + reunion.getObjet(),
                "Le " + JOUR_HEURE.format(reunion.getPrevueLe()) + ", " + reunion.getLieu() + "."
                        + (reunion.getOrdreDuJour() == null ? "" : " Ordre du jour : " + reunion.getOrdreDuJour()));
        return fiche(exercice);
    }

    /** Feuille de présence, compte rendu et pièces, enregistrés ensemble ; corrigeables tant que le budget se prépare. */
    @Transactional
    public GroupeTravailOutput tenirReunion(TenirReunionInput input) {
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        exigerSecretariat(exercice);
        GroupeTravailEntity groupe = groupe(exercice, EtatActe.SIGNE,
                "Le groupe se réunit une fois sa décision signée.");
        ReunionGroupeEntity reunion = reunionRepository.findById(input.reunionId())
                .filter(r -> r.getGroupeId().equals(groupe.getId()))
                .orElseThrow(() -> new RessourceIntrouvableException("Cette réunion n'existe pas."));
        if (horloge.instant().isBefore(reunion.getPrevueLe())) {
            throw new ConflitMetierException("REUNION_A_VENIR", "La réunion n'a pas encore eu lieu.");
        }
        reunion.setCompteRendu(texte(input.compteRendu(), 8000, "COMPTE_RENDU_OBLIGATOIRE", "Rédigez le compte rendu."));
        Set<UUID> presents = new HashSet<>(input.presents() == null ? List.of() : input.presents());
        reunion.getPresences().clear();
        groupe.getMembres().forEach(m -> reunion.getPresences()
                .add(new PresenceReunion(m.getUtilisateurId(), presents.contains(m.getUtilisateurId()))));
        reunion.setTenuePar(moi());
        reunion.setTenueLe(horloge.instant());
        reunionRepository.saveAndFlush(reunion);
        for (MultipartFile piece : input.pieces() == null ? List.<MultipartFile>of() : input.pieces()) {
            pieces.deposer(exercice.getId(), ObjetPiece.REUNION, reunion.getId(), piece,
                    "Budget " + exercice.getAnnee() + ", réunion : " + reunion.getObjet());
        }
        if (reunion.getType() == TypeReunion.CONCERTATION) {
            chronogramme.faite(exercice.getId(), EtapeCampagne.CONCERTATION);
        }
        return fiche(exercice);
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    /** La DPD, ou le bureau du groupe : son secrétaire tient les réunions. */
    private void exigerSecretariat(ExerciceBudgetaireEntity exercice) {
        if (!appartenance.estAuBureau(exercice.getId())) {
            utilsService.hasPermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        }
    }

    private List<MembreGroupe> controler(List<PreparerGroupeInput.Membre> membres) {
        if (membres == null || membres.stream().anyMatch(m -> m.utilisateurId() == null || m.role() == null)) {
            throw new RequeteInvalideException("MEMBRES_OBLIGATOIRES", "Désignez les membres et leur rôle.");
        }
        Set<UUID> comptes = membres.stream().map(PreparerGroupeInput.Membre::utilisateurId).collect(Collectors.toSet());
        if (comptes.size() < membres.size()) {
            throw new RequeteInvalideException("MEMBRE_EN_DOUBLE", "Une personne figure deux fois dans la liste.");
        }
        for (RoleMembre role : List.of(RoleMembre.PRESIDENT, RoleMembre.SECRETAIRE)) {
            if (membres.stream().filter(m -> m.role() == role).count() != 1) {
                throw new RequeteInvalideException("BUREAU_INCOMPLET", "Désignez un président et un secrétaire, un de chaque.");
            }
        }
        if (compteRepository.findAllById(comptes).stream().filter(UtilisateurEntity::isActif).count() < comptes.size()) {
            throw new RequeteInvalideException("MEMBRE_INCONNU", "Un des membres n'a pas de compte actif.");
        }
        return membres.stream().map(m -> new MembreGroupe(m.utilisateurId(), m.role())).toList();
    }

    private GroupeTravailEntity groupe(ExerciceBudgetaireEntity exercice, EtatActe attendu, String message) {
        return groupeRepository.findByExerciceId(exercice.getId()).filter(g -> g.getEtat() == attendu)
                .orElseThrow(() -> new ConflitMetierException("GROUPE_ETAT", message));
    }

    private GroupeTravailEntity aSigner(ExerciceBudgetaireEntity exercice) {
        GroupeTravailEntity groupe = groupe(exercice, EtatActe.A_SIGNER, "Aucune décision n'attend votre signature.");
        if (moi().equals(groupe.getSoumisPar())) {
            throw new ConflitMetierException("DECISION_PAR_LE_DEMANDEUR",
                    "Vous avez présenté cette décision : une autre personne la signe.");
        }
        return groupe;
    }

    /** Une dérogation par membre, au titre de la décision ; celles d'une décision remplacée tombent. */
    private void donnerLesDroits(ExerciceBudgetaireEntity exercice, GroupeTravailEntity groupe, String ancienne) {
        String motif = "Groupe de travail du budget " + exercice.getAnnee();
        if (ancienne != null) {
            derogationRepository.findAll().stream().filter(d -> motif.equals(d.getMotif())
                    && d.getStatut() == StatutDerogation.ACTIVE).forEach(d -> d.setStatut(StatutDerogation.REVOQUEE));
        }
        UtilisateurEntity signataire = compteRepository.findById(UUID.fromString(moi())).orElse(null);
        Instant fin = exercice.getDateDebut().plusMonths(MOIS_APRES_OUVERTURE)
                .atStartOfDay(BudgetaireConfiguration.FUSEAU_SODEPA).toInstant();
        derogationRepository.saveAll(compteRepository.findAllById(comptes(groupe)).stream()
                .map(u -> DerogationPermissionEntity.builder().id(UUID.randomUUID()).utilisateur(u)
                        .permission(Permissions.GET_BUDGET_CAMPAGNE_INFO).dateDebut(horloge.instant()).dateFin(fin)
                        .statut(StatutDerogation.ACTIVE).motif(motif).referenceDecision(groupe.getDecisionReference())
                        .accordePar(signataire).dateCreation(horloge.instant()).build()).toList());
    }

    private static Set<UUID> comptes(GroupeTravailEntity groupe) {
        return groupe.getMembres().stream().map(MembreGroupe::getUtilisateurId).collect(Collectors.toSet());
    }

    // ─── Sorties ────────────────────────────────────────────────────────────

    private GroupeTravailOutput enregistrer(ExerciceBudgetaireEntity exercice, GroupeTravailEntity groupe) {
        groupeRepository.saveAndFlush(groupe);
        return fiche(exercice);
    }

    private GroupeTravailOutput fiche(ExerciceBudgetaireEntity exercice) {
        boolean ouverte = enCours.estOuverte(exercice);
        boolean prepare = ouverte && utilsService.detientUnePermission(Permissions.PREPARER_BUDGET_CAMPAGNE);
        GroupeTravailEntity g = groupeRepository.findByExerciceId(exercice.getId()).orElse(null);
        if (g == null) {
            return new GroupeTravailOutput(exercice.getAnnee(), null, null, List.of(), null, null, null, null, null,
                    List.of(), null, prepare, false, false);
        }
        List<ReunionGroupeEntity> reunions = reunionRepository.findByGroupeIdOrderByPrevueLe(g.getId());
        NomsActeurs noms = circuit.noms(Stream.of(Stream.of(g.getPreparePar(), g.getSignePar()),
                g.getMembres().stream().map(m -> m.getUtilisateurId().toString()),
                reunions.stream().flatMap(r -> Stream.concat(Stream.of(r.getConvoqueePar(), r.getTenuePar()),
                        r.getPresences().stream().map(p -> p.getUtilisateurId().toString()))))
                .flatMap(Function.identity()));
        Map<UUID, List<PieceCampagneOutput>> deposees = pieces.parObjet(reunions.stream().map(ReunionGroupeEntity::getId)
                .toList());
        return new GroupeTravailOutput(exercice.getAnnee(), g.getEtat(), g.getMotifRefus(), membres(g, noms),
                noms.de(g.getPreparePar()), g.getPrepareLe(), g.getDecisionReference(), noms.de(g.getSignePar()),
                g.getSigneLe(), reunions.stream().map(r -> reunion(r, noms, deposees)).toList(),
                appartenance.monRole(exercice.getId()).orElse(null), prepare && g.getEtat() != EtatActe.A_SIGNER,
                ouverte && g.getEtat() == EtatActe.A_SIGNER && !moi().equals(g.getSoumisPar())
                        && utilsService.detientUnePermission(Permissions.SIGNER_BUDGET_CAMPAGNE),
                g.getEtat() == EtatActe.SIGNE && (prepare || (ouverte && appartenance.estAuBureau(exercice.getId()))));
    }

    private static ReunionOutput reunion(ReunionGroupeEntity r, NomsActeurs noms, Map<UUID, List<PieceCampagneOutput>> pieces) {
        return new ReunionOutput(r.getId(), r.getType(), r.getType().libelle(), r.getObjet(), r.getPrevueLe(),
                r.getLieu(), r.getOrdreDuJour(), noms.de(r.getConvoqueePar()), r.getConvoqueeLe(), r.getCompteRendu(),
                noms.de(r.getTenuePar()), r.getTenueLe(), r.getPresences().stream()
                .map(p -> new ReunionOutput.PresenceOutput(p.getUtilisateurId(), noms.de(p.getUtilisateurId().toString()),
                        p.isPresent())).sorted(Comparator.comparing(p -> String.valueOf(p.nom()))).toList(),
                pieces.getOrDefault(r.getId(), List.of()));
    }

    /** Le président, le secrétaire, puis les membres par ordre alphabétique. */
    private static List<MembreOutput> membres(GroupeTravailEntity g, NomsActeurs noms) {
        return g.getMembres().stream().map(m -> new MembreOutput(m.getUtilisateurId(),
                        noms.de(m.getUtilisateurId().toString()), m.getRole(), m.getRole().libelle()))
                .sorted(Comparator.comparing(MembreOutput::role).thenComparing(m -> String.valueOf(m.nom()))).toList();
    }

    private byte[] editer(ExerciceBudgetaireEntity exercice, GroupeTravailEntity g) {
        NomsActeurs noms = circuit.noms(Stream.concat(Stream.of(g.getSignePar()).filter(Objects::nonNull),
                g.getMembres().stream().map(m -> m.getUtilisateurId().toString())));
        return actes.decisionGroupe(exercice.getAnnee(), g, membres(g, noms), noms.de(g.getSignePar()));
    }

    private static String nomDecision(ExerciceBudgetaireEntity exercice) {
        return "decision-groupe-travail-budget-" + exercice.getAnnee() + ".pdf";
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}
