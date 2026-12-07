package com.sodepa.erp.authorisation.application;

import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.presentation.responses.DemandeProfilOutput;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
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

    private final IamGouvernanceService iam;
    private final CircuitReferentielBudgetaire circuit;
    private final MakerCheckerRequestJpaRepo demandes;
    private final UserRepository utilisateurs;
    private final PosteRepository postes;
    private final ProfilFonctionnelRepository profils;
    private final UtilsService utilsService;
    private final Clock horloge;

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
        refuserSiDemandeEnAttente(MakerCheckerEntityName.PROFIL_COMPTE, compteId, "ce compte");
        iam.controlerAttribution(compteId, codeProfil, dateFin);

        Map<String, Object> charge = charge(OperationProfil.ATTRIBUER, codeProfil);
        mettre(charge, UNITE_ID, uniteOrganisationnelleId);
        mettre(charge, SITE, codeMagasinOuSite);
        mettre(charge, EXERCICE, exerciceAutorise);
        mettre(charge, DATE_FIN, dateFin);
        return soumettre(MakerCheckerEntityName.PROFIL_COMPTE, compteId, charge, MakerCheckerOperationType.CREATE);
    }

    /** Demande le retrait d'un profil attribué à un compte. */
    @Transactional
    public SubmissionOutput demanderRetrait(UUID compteId, UUID affectationId) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        refuserSiDemandeEnAttente(MakerCheckerEntityName.PROFIL_COMPTE, compteId, "ce compte");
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
        refuserSiDemandeEnAttente(MakerCheckerEntityName.PROFIL_POSTE, posteId, "ce poste");
        iam.controlerRattachement(posteId, codeProfil);
        return soumettre(MakerCheckerEntityName.PROFIL_POSTE, posteId,
                charge(OperationProfil.RATTACHER, codeProfil), MakerCheckerOperationType.CREATE);
    }

    /** Demande le détachement d'un profil d'un poste. */
    @Transactional
    public SubmissionOutput demanderDetachement(UUID posteId, String codeProfil) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        refuserSiDemandeEnAttente(MakerCheckerEntityName.PROFIL_POSTE, posteId, "ce poste");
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

    // ─── Files d'attente ────────────────────────────────────────────────────

    /**
     * Demandes en attente que l'appelant peut trancher : les siennes sont
     * écartées, il ne pourrait que se les voir refuser.
     *
     * @param type {@code PROFIL_COMPTE} ou {@code PROFIL_POSTE}
     */
    @Transactional(readOnly = true)
    public PageRecord<DemandeProfilOutput> demandesAValider(MakerCheckerEntityName type, Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
        String moi = utilsService.getCurrentUserData().userId();
        return CircuitReferentielBudgetaire.versPageRecord(demandes
                .findAllByEntityNameAndStatusAndMakerIdNot(type, MakerCheckerStatus.PENDING, moi,
                        CircuitReferentielBudgetaire.page(pageable, Sort.by(Sort.Direction.DESC, "createdAt")))
                .map(this::versSortie));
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

    private void refuserSiDemandeEnAttente(MakerCheckerEntityName type, UUID objetId, String objet) {
        circuit.refuserSiDemandeEnAttente(type, objetId, "DEMANDE_EN_ATTENTE",
                "Une demande sur les profils de " + objet + " attend déjà sa validation : faites-la trancher d'abord.");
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
        UUID auteurId = uuidOuRien(d.getMakerId());
        String auteurNom = auteurId == null ? null
                : utilisateurs.findById(auteurId).map(CircuitReferentielBudgetaire::nomComplet).orElse(null);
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
                profil.map(ProfilFonctionnelEntity::getLibelle).orElse(null),
                dateOuRien(texte(c, DATE_FIN)),
                uuidOuRien(texte(c, AFFECTATION_ID)),
                d.getMakerId(),
                auteurNom,
                d.getCreatedAt(),
                d.getExpiredAt());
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
