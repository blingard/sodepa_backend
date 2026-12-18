package com.sodepa.erp.authorisation.application;

import com.sodepa.erp.authorisation.application.inputs.AttributionProfilInput;
import com.sodepa.erp.authorisation.application.inputs.RattachementProfilInput;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilCompte;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilFonctionnel;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilPoste;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationRegleSod;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.authorisation.presentation.requests.DemandeProfilFonctionnelRequest;
import com.sodepa.erp.authorisation.presentation.requests.DemandeRegleSodRequest;
import com.sodepa.erp.authorisation.presentation.responses.DemandeProfilFonctionnelOutput;
import com.sodepa.erp.authorisation.presentation.responses.DemandeProfilOutput;
import com.sodepa.erp.authorisation.presentation.responses.DemandeRegleSodOutput;
import com.sodepa.erp.authorisation.presentation.responses.FicheProfilFonctionnel;
import com.sodepa.erp.authorisation.presentation.responses.FicheRegleSod;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Maker-checker sur les écritures qui donnent des droits par profil (#208) :
 * attribution et retrait d'un profil à un compte, rattachement et détachement
 * d'un profil à un poste.
 *
 * <p>
 * Jusque-là immédiates, ces écritures laissaient une seule personne accorder
 * des droits, y compris à un complice ; or les comptes qui reçoivent un profil
 * sont des consultants et auditeurs, précisément les accès à faire contrôler.
 * Désormais l'auteur soumet une demande ({@code INIT_UPDATE_USER}) et un second
 * utilisateur la tranche ({@code VALIDATE_OR_REJECT_USER}) : le même couple que
 * le circuit « Modification des comptes », que la fin de l'initialisation exige
 * déjà relayé par deux employés.
 * </p>
 *
 * <p>
 * L'objet d'une demande est le compte (attribution, retrait) ou le poste
 * (rattachement, détachement) : une seule demande attend à la fois sur un même
 * compte ou un même poste, ce qui évite deux demandes qui, validées l'une après
 * l'autre, cumuleraient ce que la matrice de séparation des tâches interdit.
 * Les règles d'{@link IamGouvernanceService} sont vérifiées à la soumission,
 * puis rejouées à la validation : le compte, le profil ou les droits ont pu
 * changer entre-temps. Une demande que les règles refusent reste en attente,
 * le valideur la rejette.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProfilsSousControle {

    static final String OPERATION = "operation";
    static final String CODE_PROFIL = "codeProfil";
    static final String DATE_FIN = "dateFin";
    static final String AFFECTATION_ID = "affectationId";
    static final String UNITE_ID = "uniteOrganisationnelleId";
    static final String SITE = "codeMagasinOuSite";
    static final String EXERCICE = "exerciceAutorise";
    static final String LIBELLE = "libelle";
    static final String DESCRIPTION = "description";
    static final String PLAFOND_ENGAGEMENT = "plafondEngagementFcfa";
    static final String MFA_REQUIS = "mfaRequis";
    static final String PERMISSIONS = "permissions";
    static final String TYPE_INCOMPATIBILITE = "typeIncompatibilite";
    static final String ELEMENT_A = "elementA";
    static final String ELEMENT_B = "elementB";
    static final String REGLE_GESTION_REF = "regleGestionRef";
    static final String RISQUE_METIER = "risqueMetier";
    static final String BLOQUANT = "bloquant";

    private final IamGouvernanceService iam;
    private final CircuitReferentielBudgetaire circuit;
    private final MakerCheckerRequestJpaRepo demandes;
    private final UserRepository utilisateurs;
    private final PosteRepository postes;
    private final ProfilFonctionnelRepository profils;
    private final RegleSodRepository regles;
    private final UtilsService utilsService;
    private final Clock horloge;
    private final ControleCreation controleCreation;
    private final RegleCreationProfilCompte regleProfilCompte;
    private final RegleCreationProfilPoste regleProfilPoste;
    private final RegleCreationProfilFonctionnel regleProfilFonctionnel;
    private final RegleCreationRegleSod regleRegleSod;

    // ─── Profils d'un compte ────────────────────────────────────────────────

    /**
     * Demande l'attribution d'un profil à un compte hors employé. Rien n'est
     * accordé avant la validation.
     *
     * @return la demande et le compte visé
     */
    @Transactional
    public SubmissionOutput demanderAttribution(UUID compteId, String codeProfil, UUID uniteOrganisationnelleId,
                                                String codeMagasinOuSite, Integer exerciceAutorise, LocalDate dateFin) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        refuserSiDemandeEnAttente(MakerCheckerEntityName.PROFIL_COMPTE, compteId, "les profils de ce compte");
        SignalementDoublon doublon = controleCreation.exiger(regleProfilCompte, new AttributionProfilInput(compteId,
                codeProfil, uniteOrganisationnelleId, codeMagasinOuSite, exerciceAutorise, dateFin), null);

        Map<String, Object> charge = charge(OperationProfil.ATTRIBUER, codeProfil);
        mettre(charge, UNITE_ID, uniteOrganisationnelleId);
        mettre(charge, SITE, codeMagasinOuSite);
        mettre(charge, EXERCICE, exerciceAutorise);
        mettre(charge, DATE_FIN, dateFin);
        return soumettre(MakerCheckerEntityName.PROFIL_COMPTE, compteId, charge, MakerCheckerOperationType.CREATE,
                doublon);
    }

    /** Contrôle une attribution sans rien écrire : refus champ par champ. */
    @Transactional(readOnly = true)
    public VerificationCreation verifierAttribution(AttributionProfilInput attribution) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        return controleCreation.verifier(regleProfilCompte, attribution);
    }

    /** Demande le retrait d'un profil attribué à un compte. */
    @Transactional
    public SubmissionOutput demanderRetrait(UUID compteId, UUID affectationId) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        refuserSiDemandeEnAttente(MakerCheckerEntityName.PROFIL_COMPTE, compteId, "les profils de ce compte");
        AffectationProfilUtilisateurEntity attribution = iam.controlerRetrait(compteId, affectationId);

        Map<String, Object> charge = charge(OperationProfil.RETIRER, attribution.getProfil().getCode());
        mettre(charge, AFFECTATION_ID, affectationId);
        return soumettre(MakerCheckerEntityName.PROFIL_COMPTE, compteId, charge, MakerCheckerOperationType.DELETE);
    }

    /**
     * Valide ou rejette une demande sur les profils d'un compte. Validée, elle
     * est appliquée après que ses règles ont été rejouées.
     */
    @Transactional
    public void deciderProfilCompte(UUID requestId, MakerCheckerStatus decision, String notes) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
        CircuitReferentielBudgetaire.DecisionOuverte ouverte = circuit.ouvrirDecision(
                MakerCheckerEntityName.PROFIL_COMPTE, requestId, decision, notes,
                "Demande sur les profils d'un compte introuvable : " + requestId + ".");
        if (ouverte.acceptee()) {
            MakerCheckerRequestEntity demande = ouverte.demande();
            Map<String, Object> c = demande.getPayload();
            UUID compteId = UUID.fromString(demande.getEntityPk());
            switch (operationLisible(demande)) {
                case ATTRIBUER -> iam.affecterProfilAUtilisateur(compteId, texte(c, CODE_PROFIL), uuid(c, UNITE_ID),
                        texte(c, SITE), entier(c, EXERCICE), date(c, DATE_FIN));
                case RETIRER -> iam.retirerProfilDUtilisateur(compteId, uuid(c, AFFECTATION_ID));
                default -> throw demandeIllisible(demande);
            }
        }
        circuit.cloturer(ouverte, notes);
    }

    // ─── Profils d'un poste ─────────────────────────────────────────────────

    /** Demande le rattachement d'un profil à un poste. */
    @Transactional
    public SubmissionOutput demanderRattachement(UUID posteId, String codeProfil) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        refuserSiDemandeEnAttente(MakerCheckerEntityName.PROFIL_POSTE, posteId, "les profils de ce poste");
        SignalementDoublon doublon = controleCreation.exiger(regleProfilPoste,
                new RattachementProfilInput(posteId, codeProfil), null);
        return soumettre(MakerCheckerEntityName.PROFIL_POSTE, posteId,
                charge(OperationProfil.RATTACHER, codeProfil), MakerCheckerOperationType.CREATE, doublon);
    }

    /** Contrôle un rattachement sans rien écrire : refus champ par champ, profil déjà rattaché (doublon certain). */
    @Transactional(readOnly = true)
    public VerificationCreation verifierRattachement(RattachementProfilInput rattachement) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        return controleCreation.verifier(regleProfilPoste, rattachement);
    }

    /** Demande le détachement d'un profil d'un poste. */
    @Transactional
    public SubmissionOutput demanderDetachement(UUID posteId, String codeProfil) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        refuserSiDemandeEnAttente(MakerCheckerEntityName.PROFIL_POSTE, posteId, "les profils de ce poste");
        ProfilPosteEntity rattachement = iam.controlerDetachement(posteId, codeProfil);
        return soumettre(MakerCheckerEntityName.PROFIL_POSTE, posteId,
                charge(OperationProfil.DETACHER, rattachement.getProfil().getCode()), MakerCheckerOperationType.DELETE);
    }

    /** Valide ou rejette une demande sur les profils d'un poste. */
    @Transactional
    public void deciderProfilPoste(UUID requestId, MakerCheckerStatus decision, String notes) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
        CircuitReferentielBudgetaire.DecisionOuverte ouverte = circuit.ouvrirDecision(
                MakerCheckerEntityName.PROFIL_POSTE, requestId, decision, notes,
                "Demande sur les profils d'un poste introuvable : " + requestId + ".");
        if (ouverte.acceptee()) {
            MakerCheckerRequestEntity demande = ouverte.demande();
            Map<String, Object> c = demande.getPayload();
            UUID posteId = UUID.fromString(demande.getEntityPk());
            switch (operationLisible(demande)) {
                case RATTACHER -> iam.rattacherProfilAuPoste(posteId, texte(c, CODE_PROFIL));
                case DETACHER -> iam.detacherProfilDuPoste(posteId, texte(c, CODE_PROFIL));
                default -> throw demandeIllisible(demande);
            }
        }
        circuit.cloturer(ouverte, notes);
    }

    // ─── Définition des profils fonctionnels (#217, CRIT-01) ────────────────

    /**
     * Demande la création ou la modification d'un profil fonctionnel (et de ses permissions).
     * Rien n'est modifié avant la validation par un second utilisateur via workflow / maker-checker.
     */
    @Transactional
    public SubmissionOutput demanderProfilFonctionnel(DemandeProfilFonctionnelRequest request) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        if (request == null) {
            throw new RequeteInvalideException("LIBELLE_PROFIL_OBLIGATOIRE", "Le libellé du profil fonctionnel est obligatoire.");
        }
        if (request.code() == null || request.code().isBlank()) {
            return demanderCreationProfil(request);
        }
        String normalizedCode = request.code().trim().toUpperCase(java.util.Locale.ROOT);
        if (profils.findByCodeIgnoreCase(normalizedCode).isEmpty()) {
            throw new RequeteInvalideException("PROFIL_INCONNU", "Aucun profil ne porte le code " + normalizedCode
                    + " : pour créer un profil, laissez le code vide, il sera attribué à la validation.");
        }
        ProfilFonctionnelEntity candidat = ProfilFonctionnelEntity.builder()
                .code(normalizedCode)
                .libelle(request.libelle())
                .description(request.description())
                .plafondEngagementFcfa(request.plafondEngagementFcfa())
                .mfaRequis(request.mfaRequis())
                .permissions(request.permissions() != null ? new java.util.HashSet<>(request.permissions()) : new java.util.HashSet<>())
                .actif(true)
                .build();

        Optional<ProfilFonctionnelEntity> existant = iam.controlerProfilFonctionnel(candidat);
        UUID objetId = existant.map(ProfilFonctionnelEntity::getId)
                .orElseGet(() -> objetIdPourCode("PROFIL_FONCTIONNEL", normalizedCode));
        refuserSiDemandeEnAttente(MakerCheckerEntityName.PROFIL_FONCTIONNEL, objetId, "le profil " + normalizedCode);

        MakerCheckerOperationType op = existant.isPresent()
                ? MakerCheckerOperationType.UPDATE
                : MakerCheckerOperationType.CREATE;
        return soumettre(MakerCheckerEntityName.PROFIL_FONCTIONNEL, objetId, chargeProfil(request, normalizedCode), op);
    }

    /**
     * Demande la création d'un profil : son code ({@code PF-AAAA-NNNN}) est
     * attribué à la validation ; un profil de même libellé demande un motif.
     */
    private SubmissionOutput demanderCreationProfil(DemandeProfilFonctionnelRequest request) {
        SignalementDoublon doublon = controleCreation.exiger(regleProfilFonctionnel, request, request.motifDoublon());
        return soumettre(MakerCheckerEntityName.PROFIL_FONCTIONNEL, UUID.randomUUID(), chargeProfil(request, null),
                MakerCheckerOperationType.CREATE, doublon);
    }

    /** Contrôle une création de profil sans rien écrire : refus champ par champ, profil de même libellé. */
    @Transactional(readOnly = true)
    public VerificationCreation verifierProfilFonctionnel(DemandeProfilFonctionnelRequest request) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        return controleCreation.verifier(regleProfilFonctionnel, request);
    }

    private static Map<String, Object> chargeProfil(DemandeProfilFonctionnelRequest request, String code) {
        Map<String, Object> charge = charge(OperationProfil.CREER_OU_MODIFIER_PROFIL, code);
        mettre(charge, LIBELLE, request.libelle() != null ? request.libelle().trim() : null);
        mettre(charge, DESCRIPTION, request.description());
        if (request.plafondEngagementFcfa() != null) {
            charge.put(PLAFOND_ENGAGEMENT, request.plafondEngagementFcfa().toPlainString());
        }
        charge.put(MFA_REQUIS, request.mfaRequis());
        List<String> permsTriees = request.permissions() == null ? List.of()
                : request.permissions().stream().filter(java.util.Objects::nonNull).map(Enum::name).sorted().toList();
        charge.put(PERMISSIONS, permsTriees);
        return charge;
    }

    /**
     * Valide ou rejette une demande de création/modification d'un profil fonctionnel (#217, CRIT-01).
     */
    @Transactional
    public void deciderProfilFonctionnel(UUID requestId, MakerCheckerStatus decision, String notes) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
        CircuitReferentielBudgetaire.DecisionOuverte ouverte = circuit.ouvrirDecision(
                MakerCheckerEntityName.PROFIL_FONCTIONNEL, requestId, decision, notes,
                "Demande de profil fonctionnel introuvable : " + requestId + ".");
        if (ouverte.acceptee()) {
            MakerCheckerRequestEntity demande = ouverte.demande();
            if (operationLisible(demande) != OperationProfil.CREER_OU_MODIFIER_PROFIL) {
                throw demandeIllisible(demande);
            }
            ProfilFonctionnelEntity propose = profilPropose(demande.getPayload());
            if (demande.getCheckerOperationType() == MakerCheckerOperationType.CREATE) {
                // Création : règles et code attribué maintenant (PF-AAAA-NNNN).
                controleCreation.exigerALaCreation(regleProfilFonctionnel, new DemandeProfilFonctionnelRequest(null,
                        propose.getLibelle(), propose.getDescription(), propose.getPlafondEngagementFcfa(),
                        propose.isMfaRequis(), propose.getPermissions(), null));
                iam.creerProfilDepuisCircuit(propose);
            } else {
                iam.creerOuMettreAJourProfil(propose);
            }
        }
        circuit.cloturer(ouverte, notes);
    }

    // ─── Matrice de Séparation des Tâches SoD (#217, HIGH-01) ───────────────

    /**
     * Demande la création ou la mise à jour d'une règle de séparation des tâches (SoD).
     * Rien n'est appliqué avant la validation par un second utilisateur via workflow / maker-checker.
     */
    @Transactional
    public SubmissionOutput demanderRegleSod(DemandeRegleSodRequest request) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        if (request == null) {
            throw new RequeteInvalideException("LIBELLE_REGLE_SOD_OBLIGATOIRE", "Le libellé de la règle SoD est obligatoire.");
        }
        if (request.codeRegle() == null || request.codeRegle().isBlank()) {
            return demanderCreationRegleSod(request);
        }
        String normalizedCode = request.codeRegle().trim().toUpperCase(java.util.Locale.ROOT);
        if (regles.findByCodeRegleIgnoreCase(normalizedCode).isEmpty()) {
            throw new RequeteInvalideException("REGLE_SOD_INCONNUE", "Aucune règle SoD ne porte le code " + normalizedCode
                    + " : pour créer une règle, laissez le code vide, il sera attribué à la validation.");
        }
        RegleSodEntity candidate = RegleSodEntity.builder()
                .codeRegle(normalizedCode)
                .libelle(request.libelle())
                .typeIncompatibilite(request.typeIncompatibilite())
                .elementA(request.elementA())
                .elementB(request.elementB())
                .regleGestionRef(request.regleGestionRef())
                .risqueMetier(request.risqueMetier())
                .bloquant(request.bloquant())
                .actif(true)
                .build();

        Optional<RegleSodEntity> existante = iam.controlerRegleSod(candidate);
        UUID objetId = existante.map(RegleSodEntity::getId)
                .orElseGet(() -> objetIdPourCode("REGLE_SOD", normalizedCode));
        refuserSiDemandeEnAttente(MakerCheckerEntityName.REGLE_SOD, objetId, "la règle SoD " + normalizedCode);

        MakerCheckerOperationType op = existante.isPresent()
                ? MakerCheckerOperationType.UPDATE
                : MakerCheckerOperationType.CREATE;
        return soumettre(MakerCheckerEntityName.REGLE_SOD, objetId, chargeRegleSod(request, normalizedCode), op);
    }

    /**
     * Demande la création d'une règle SoD : son code ({@code RS-AAAA-NNNN}) est
     * attribué à la validation ; une règle de même type sur les mêmes éléments
     * demande un motif.
     */
    private SubmissionOutput demanderCreationRegleSod(DemandeRegleSodRequest request) {
        SignalementDoublon doublon = controleCreation.exiger(regleRegleSod, request, request.motifDoublon());
        return soumettre(MakerCheckerEntityName.REGLE_SOD, UUID.randomUUID(), chargeRegleSod(request, null),
                MakerCheckerOperationType.CREATE, doublon);
    }

    /** Contrôle une création de règle SoD sans rien écrire : refus champ par champ, règle sur les mêmes éléments. */
    @Transactional(readOnly = true)
    public VerificationCreation verifierRegleSod(DemandeRegleSodRequest request) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        return controleCreation.verifier(regleRegleSod, request);
    }

    private static Map<String, Object> chargeRegleSod(DemandeRegleSodRequest request, String code) {
        Map<String, Object> charge = charge(OperationProfil.CREER_OU_MODIFIER_REGLE_SOD, code);
        mettre(charge, LIBELLE, request.libelle() != null ? request.libelle().trim() : null);
        mettre(charge, TYPE_INCOMPATIBILITE, request.typeIncompatibilite());
        mettre(charge, ELEMENT_A, request.elementA() != null ? request.elementA().trim().toUpperCase(java.util.Locale.ROOT) : null);
        mettre(charge, ELEMENT_B, request.elementB() != null ? request.elementB().trim().toUpperCase(java.util.Locale.ROOT) : null);
        mettre(charge, REGLE_GESTION_REF, request.regleGestionRef());
        mettre(charge, RISQUE_METIER, request.risqueMetier());
        charge.put(BLOQUANT, request.bloquant());
        return charge;
    }

    /**
     * Valide ou rejette une demande sur une règle SoD (#217, HIGH-01).
     */
    @Transactional
    public void deciderRegleSod(UUID requestId, MakerCheckerStatus decision, String notes) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
        CircuitReferentielBudgetaire.DecisionOuverte ouverte = circuit.ouvrirDecision(
                MakerCheckerEntityName.REGLE_SOD, requestId, decision, notes,
                "Demande de règle SoD introuvable : " + requestId + ".");
        if (ouverte.acceptee()) {
            MakerCheckerRequestEntity demande = ouverte.demande();
            if (operationLisible(demande) != OperationProfil.CREER_OU_MODIFIER_REGLE_SOD) {
                throw demandeIllisible(demande);
            }
            RegleSodEntity proposee = reglePropose(demande.getPayload());
            if (demande.getCheckerOperationType() == MakerCheckerOperationType.CREATE) {
                // Création : règles et code attribué maintenant (RS-AAAA-NNNN).
                controleCreation.exigerALaCreation(regleRegleSod, new DemandeRegleSodRequest(null,
                        proposee.getLibelle(), proposee.getTypeIncompatibilite(), proposee.getElementA(),
                        proposee.getElementB(), proposee.getRegleGestionRef(), proposee.getRisqueMetier(),
                        proposee.isBloquant(), null));
                iam.creerRegleSodDepuisCircuit(proposee);
            } else {
                iam.creerRegleSod(proposee);
            }
        }
        circuit.cloturer(ouverte, notes);
    }

    // ─── Files d'attente ────────────────────────────────────────────────────

    /**
     * Demandes en attente que l'appelant peut trancher : les siennes sont
     * écartées, il ne pourrait que se les voir refuser.
     *
     * @param type {@code PROFIL_COMPTE} ou {@code PROFIL_POSTE}
     */
    @Transactional(readOnly = true)
    public PageRecord<DemandeProfilOutput> demandesAValider(MakerCheckerEntityName type, Pageable pageable) {
        return aValider(type, pageable, this::versSortie);
    }

    /**
     * Demandes de création ou de modification d'un profil fonctionnel que
     * l'appelant peut trancher, avec la fiche proposée, la fiche en vigueur,
     * les permissions gagnées et perdues, et le nombre de porteurs (#221).
     */
    @Transactional(readOnly = true)
    public PageRecord<DemandeProfilFonctionnelOutput> profilsFonctionnelsAValider(Pageable pageable) {
        return aValider(MakerCheckerEntityName.PROFIL_FONCTIONNEL, pageable, this::versSortieProfilFonctionnel);
    }

    /**
     * Demandes sur la matrice de séparation des tâches que l'appelant peut
     * trancher, avec la règle proposée et la règle en vigueur (#221).
     */
    @Transactional(readOnly = true)
    public PageRecord<DemandeRegleSodOutput> reglesSodAValider(Pageable pageable) {
        return aValider(MakerCheckerEntityName.REGLE_SOD, pageable, this::versSortieRegleSod);
    }

    private <T> PageRecord<T> aValider(MakerCheckerEntityName type, Pageable pageable,
                                       Function<MakerCheckerRequestEntity, T> versSortie) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
        String moi = utilsService.getCurrentUserData().userId();
        return CircuitReferentielBudgetaire.versPageRecord(demandes
                .findAllByEntityNameAndStatusAndMakerIdNot(type, MakerCheckerStatus.PENDING, moi,
                        CircuitReferentielBudgetaire.page(pageable, Sort.by(Sort.Direction.DESC, "createdAt")))
                .map(versSortie));
    }

    /**
     * Demandes en attente sur un compte ou un poste, quel qu'en soit l'auteur :
     * la fiche les montre « en attente » à celui qui vient de soumettre.
     */
    @Transactional(readOnly = true)
    public List<DemandeProfilOutput> demandesEnCours(MakerCheckerEntityName type, UUID objetId) {
        utilsService.hasPermission(Permissions.GET_FULL_USER_INFO);
        Instant maintenant = horloge.instant();
        return demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                        objetId.toString(), type, MakerCheckerStatus.PENDING).stream()
                .filter(d -> d.getExpiredAt() == null || d.getExpiredAt().isAfter(maintenant))
                .map(this::versSortie)
                .toList();
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    /**
     * Refuse une seconde demande sur le même objet. {@code objet} complète « Une demande sur… » :
     * « les profils de ce compte », « le profil X », « la règle SoD X ».
     */
    private void refuserSiDemandeEnAttente(MakerCheckerEntityName type, UUID objetId, String objet) {
        circuit.refuserSiDemandeEnAttente(type, objetId, "DEMANDE_EN_ATTENTE",
                "Une demande sur " + objet + " attend déjà sa validation : faites-la trancher d'abord.");
    }

    /** Soumet une création contrôlée : la demande garde sa clé de doublon, et le motif s'il y en a un. */
    private SubmissionOutput soumettre(MakerCheckerEntityName type, UUID objetId, Map<String, Object> charge,
                                       MakerCheckerOperationType operation, SignalementDoublon doublon) {
        UUID requestId = circuit.soumettre(type, objetId, charge, operation, doublon);
        log.info("Création {} {} {} soumise sur {} (demande {}).", type, charge.get(OPERATION), charge.get(CODE_PROFIL),
                objetId, requestId);
        return new SubmissionOutput(requestId, objetId);
    }

    private SubmissionOutput soumettre(MakerCheckerEntityName type, UUID objetId, Map<String, Object> charge,
                                       MakerCheckerOperationType operation) {
        UUID requestId = circuit.soumettre(type, objetId, charge, operation);
        log.info("Demande {} {} {} soumise sur {} (demande {}).", type, charge.get(OPERATION), charge.get(CODE_PROFIL),
                objetId, requestId);
        return new SubmissionOutput(requestId, objetId);
    }

    private static Map<String, Object> charge(OperationProfil operation, String codeProfil) {
        Map<String, Object> charge = new LinkedHashMap<>();
        charge.put(OPERATION, operation.name());
        charge.put(CODE_PROFIL, codeProfil == null ? null : codeProfil.trim());
        return charge;
    }

    /** Valeurs en texte : la charge est stockée en JSON et relue sans convertisseur de dates. */
    private static void mettre(Map<String, Object> charge, String cle, Object valeur) {
        if (valeur != null) {
            charge.put(cle, valeur instanceof Number ? valeur : valeur.toString());
        }
    }

    private static OperationProfil operation(Map<String, Object> c) {
        String valeur = texte(c, OPERATION);
        if (valeur == null) {
            return null;
        }
        try {
            return OperationProfil.valueOf(valeur);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static OperationProfil operationLisible(MakerCheckerRequestEntity demande) {
        OperationProfil operation = operation(demande.getPayload());
        if (operation == null) {
            throw demandeIllisible(demande);
        }
        return operation;
    }

    private static String texte(Map<String, Object> c, String cle) {
        Object valeur = c == null ? null : c.get(cle);
        return valeur == null ? null : valeur.toString();
    }

    private static UUID uuid(Map<String, Object> c, String cle) {
        String valeur = texte(c, cle);
        return valeur == null ? null : UUID.fromString(valeur);
    }

    /**
     * Pas d'opérateur ternaire ici : {@code cond ? n.intValue() : (… ? null : Integer)}
     * est typé {@code int} par certains compilateurs (dont celui d'AspectJ), qui
     * déballent alors le {@code null} d'un exercice absent en NullPointerException.
     */
    private static Integer entier(Map<String, Object> c, String cle) {
        Object valeur = c == null ? null : c.get(cle);
        if (valeur == null) {
            return null;
        }
        if (valeur instanceof Number n) {
            return n.intValue();
        }
        return Integer.valueOf(valeur.toString());
    }

    private static LocalDate date(Map<String, Object> c, String cle) {
        String valeur = texte(c, cle);
        return valeur == null ? null : LocalDate.parse(valeur);
    }

    private static java.math.BigDecimal decimal(Map<String, Object> c, String cle) {
        String valeur = texte(c, cle);
        return valeur == null || valeur.isBlank() ? null : new java.math.BigDecimal(valeur);
    }

    private static boolean booleen(Map<String, Object> c, String cle, boolean defaut) {
        Object valeur = c == null ? null : c.get(cle);
        if (valeur instanceof Boolean b) {
            return b;
        }
        return valeur == null ? defaut : Boolean.parseBoolean(valeur.toString());
    }

    private static java.util.Set<Permissions> permissions(Map<String, Object> c, String cle) {
        Object valeur = c == null ? null : c.get(cle);
        if (!(valeur instanceof java.util.Collection<?> items)) {
            return new java.util.HashSet<>();
        }
        java.util.Set<Permissions> result = new java.util.HashSet<>();
        for (Object item : items) {
            if (item != null) {
                result.add(Permissions.valueOf(item.toString()));
            }
        }
        return result;
    }

    /**
     * Profil tel que la demande l'appliquera : la validation et la fiche
     * montrée au valideur lisent la charge de la même façon.
     */
    private static ProfilFonctionnelEntity profilPropose(Map<String, Object> c) {
        return ProfilFonctionnelEntity.builder()
                .code(texte(c, CODE_PROFIL))
                .libelle(texte(c, LIBELLE))
                .description(texte(c, DESCRIPTION))
                .plafondEngagementFcfa(decimal(c, PLAFOND_ENGAGEMENT))
                .mfaRequis(booleen(c, MFA_REQUIS, false))
                .permissions(permissions(c, PERMISSIONS))
                .actif(true)
                .build();
    }

    /** Règle telle que la demande l'appliquera (voir {@link #profilPropose}). */
    private static RegleSodEntity reglePropose(Map<String, Object> c) {
        return RegleSodEntity.builder()
                .codeRegle(texte(c, CODE_PROFIL))
                .libelle(texte(c, LIBELLE))
                .typeIncompatibilite(texte(c, TYPE_INCOMPATIBILITE))
                .elementA(texte(c, ELEMENT_A))
                .elementB(texte(c, ELEMENT_B))
                .regleGestionRef(texte(c, REGLE_GESTION_REF))
                .risqueMetier(texte(c, RISQUE_METIER))
                .bloquant(booleen(c, BLOQUANT, true))
                .actif(true)
                .build();
    }

    private static UUID objetIdPourCode(String prefix, String codeNormalise) {
        return UUID.nameUUIDFromBytes((prefix + ":" + codeNormalise).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static ConflitMetierException demandeIllisible(MakerCheckerRequestEntity demande) {
        return new ConflitMetierException("DEMANDE_ILLISIBLE",
                "La demande " + demande.getId() + " ne dit pas quelle opération appliquer : rejetez-la.");
    }

    /**
     * Fiche de la demande pour le valideur. Une valeur qui ne se relit plus est
     * laissée vide plutôt que de rendre toute la file illisible.
     */
    private DemandeProfilOutput versSortie(MakerCheckerRequestEntity d) {
        Map<String, Object> c = d.getPayload() == null ? Map.of() : d.getPayload();
        UUID objetId = uuidOuRien(d.getEntityPk());
        String codeProfil = texte(c, CODE_PROFIL);
        Optional<ProfilFonctionnelEntity> profil = codeProfil == null ? Optional.empty() : profils.findByCodeIgnoreCase(codeProfil);
        Optional<UtilisateurEntity> compte = d.getEntityName() == MakerCheckerEntityName.PROFIL_COMPTE && objetId != null
                ? utilisateurs.findById(objetId) : Optional.empty();
        Optional<PosteEntity> poste = d.getEntityName() == MakerCheckerEntityName.PROFIL_POSTE && objetId != null
                ? postes.findById(objetId) : Optional.empty();
        return new DemandeProfilOutput(
                d.getId(),
                d.getEntityName(),
                operation(c),
                objetId,
                compte.map(UtilisateurEntity::getUsername).orElse(null),
                compte.map(CircuitReferentielBudgetaire::nomComplet).orElse(null),
                poste.map(PosteEntity::getCodePoste).orElse(null),
                poste.map(PosteEntity::getIntitule).orElse(null),
                codeProfil,
                profil.map(ProfilFonctionnelEntity::getLibelle).orElse(texte(c, LIBELLE)),
                dateOuRien(texte(c, DATE_FIN)),
                uuidOuRien(texte(c, AFFECTATION_ID)),
                d.getMakerId(),
                auteurNom(d),
                d.getCreatedAt(),
                d.getExpiredAt(),
                com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse.depuis(d));
    }

    /**
     * Fiche d'une demande de profil fonctionnel pour le valideur (#221). Le
     * profil en vigueur se cherche par code, et non par l'objet de la demande :
     * un profil créé entre la soumission et la décision est ainsi montré.
     */
    private DemandeProfilFonctionnelOutput versSortieProfilFonctionnel(MakerCheckerRequestEntity d) {
        Map<String, Object> c = d.getPayload() == null ? Map.of() : d.getPayload();
        String code = texte(c, CODE_PROFIL);
        FicheProfilFonctionnel proposition = ficheProposee(c);
        Optional<ProfilFonctionnelEntity> enVigueur = code == null ? Optional.empty() : profils.findByCodeIgnoreCase(code);
        FicheProfilFonctionnel actuel = enVigueur.map(FicheProfilFonctionnel::depuis).orElse(null);
        List<String> proposees = proposition == null ? List.of() : proposition.permissions();
        List<String> actuelles = actuel == null ? List.of() : actuel.permissions();
        IamGouvernanceService.PorteursProfil porteurs = enVigueur
                .map(p -> iam.porteursDuProfil(p.getId()))
                .orElse(IamGouvernanceService.PorteursProfil.AUCUN);
        return new DemandeProfilFonctionnelOutput(
                d.getId(),
                d.getEntityName(),
                d.getEntityPk(),
                d.getCheckerOperationType(),
                code,
                d.getMakerId(),
                auteurNom(d),
                d.getCreatedAt(),
                d.getExpiredAt(),
                proposition,
                actuel,
                proposition == null ? List.of() : proposees.stream().filter(p -> !actuelles.contains(p)).toList(),
                proposition == null ? List.of() : actuelles.stream().filter(p -> !proposees.contains(p)).toList(),
                porteurs.porteursDirects(),
                porteurs.titulairesPostes(),
                porteurs.delegataires(),
                com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse.depuis(d));
    }

    /**
     * Fiche proposée, lue sans convertir les permissions : un nom retiré du
     * code depuis la soumission reste affiché. {@code null} si la charge ne se
     * relit plus (opération inattendue, plafond illisible).
     */
    private static FicheProfilFonctionnel ficheProposee(Map<String, Object> c) {
        if (operation(c) != OperationProfil.CREER_OU_MODIFIER_PROFIL) {
            return null;
        }
        try {
            Object valeurs = c.get(PERMISSIONS);
            List<String> noms = valeurs instanceof java.util.Collection<?> items
                    ? items.stream().filter(java.util.Objects::nonNull).map(Object::toString).toList()
                    : List.of();
            return new FicheProfilFonctionnel(texte(c, CODE_PROFIL), texte(c, LIBELLE), texte(c, DESCRIPTION),
                    decimal(c, PLAFOND_ENGAGEMENT), booleen(c, MFA_REQUIS, false), FicheProfilFonctionnel.triees(noms));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Fiche d'une demande sur la matrice SoD pour le valideur (#221). */
    private DemandeRegleSodOutput versSortieRegleSod(MakerCheckerRequestEntity d) {
        Map<String, Object> c = d.getPayload() == null ? Map.of() : d.getPayload();
        String code = texte(c, CODE_PROFIL);
        FicheRegleSod actuel = code == null ? null
                : regles.findByCodeRegleIgnoreCase(code).map(FicheRegleSod::depuis).orElse(null);
        FicheRegleSod proposition = operation(c) == OperationProfil.CREER_OU_MODIFIER_REGLE_SOD
                ? normalisee(reglePropose(c), actuel != null && actuel.socle())
                : null;
        return new DemandeRegleSodOutput(
                d.getId(),
                d.getEntityName(),
                d.getEntityPk(),
                d.getCheckerOperationType(),
                code,
                d.getMakerId(),
                auteurNom(d),
                d.getCreatedAt(),
                d.getExpiredAt(),
                proposition,
                actuel,
                com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse.depuis(d));
    }

    /**
     * Règle proposée telle qu'{@link IamGouvernanceService#creerRegleSod}
     * l'enregistrera : type par défaut et majuscules, pour que le valideur
     * compare ce qui sera réellement en vigueur. Une demande ne fait ni ne
     * défait une règle socle : la proposition garde ce caractère de la règle en vigueur.
     */
    private static FicheRegleSod normalisee(RegleSodEntity r, boolean socle) {
        String type = r.getTypeIncompatibilite() == null || r.getTypeIncompatibilite().isBlank()
                ? "PERMISSION_VS_PERMISSION"
                : r.getTypeIncompatibilite().trim().toUpperCase(java.util.Locale.ROOT);
        return new FicheRegleSod(r.getCodeRegle(), r.getLibelle() == null ? null : r.getLibelle().trim(), type,
                majuscules(r.getElementA()), majuscules(r.getElementB()), r.isBloquant(), socle, r.getRegleGestionRef(),
                r.getRisqueMetier());
    }

    private static String majuscules(String valeur) {
        return valeur == null ? null : valeur.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private String auteurNom(MakerCheckerRequestEntity d) {
        UUID auteurId = uuidOuRien(d.getMakerId());
        return auteurId == null ? null
                : utilisateurs.findById(auteurId).map(CircuitReferentielBudgetaire::nomComplet).orElse(null);
    }

    private static UUID uuidOuRien(String valeur) {
        try {
            return valeur == null ? null : UUID.fromString(valeur);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static LocalDate dateOuRien(String valeur) {
        try {
            return valeur == null ? null : LocalDate.parse(valeur);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
