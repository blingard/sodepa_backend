package com.sodepa.erp.user.infrastructure.adapter;

import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.authentication.infrastructure.adapter.MotsDePasseProvisoires;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.password.GenerateurMotDePasse;
import com.sodepa.erp.user.application.outputs.DemandeRemiseMotDePasseOutput;
import com.sodepa.erp.user.application.outputs.RemiseMotDePasseOutput;
import com.sodepa.erp.user.application.outputs.RemiseMotDePasseOutput.StatutRemise;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Remise d'un mot de passe provisoire à un compte jamais activé (#219, #224).
 *
 * <p>Le recours quand le courriel de création n'est pas arrivé, ou que le
 * compte n'a pas d'adresse : le recrutement crée le compte à la validation et
 * le mot de passe tiré alors n'est connu de personne. Refusée dès que le
 * compte a défini son mot de passe : la route ne permet pas de prendre la main
 * sur un compte en service.</p>
 *
 * <p><strong>Compte sensible (#224).</strong> Celui qui connaît le mot de passe
 * provisoire peut définir le mot de passe définitif à la place du titulaire,
 * et agir sous son nom. Sur un compte qui valide, approuve, signe ou administre
 * les accès ({@link ComptesSensibles}), il contournerait les quatre yeux. La
 * remise y devient donc une demande, tranchée par un second administrateur :
 * rien n'est tiré à la soumission ; à la validation, le mot de passe part au
 * titulaire par courriel s'il a une adresse, et n'est alors vu de personne,
 * sinon il est affiché au seul valideur. Un compte ordinaire garde la remise
 * directe : un agent bloqué n'attend pas.</p>
 *
 * <p>Dans les deux cas, le titulaire est prévenu de la remise, de son auteur et
 * de son valideur ; l'avis ne contient jamais le mot de passe, qui ne passe pas
 * par le service de notifications (il en garde le corps en base).</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MotDePasseProvisoireAdapter {

    static final String USERNAME = "username";
    static final String EVENEMENT = "COMPTE_MOT_DE_PASSE_PROVISOIRE_REMIS";
    private static final DateTimeFormatter HORODATAGE =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH'h'mm").withZone(ZoneId.of("Africa/Douala"));

    private final UserRepository userRepository;
    private final UtilsService utilsService;
    private final KeycloakProvisioningPort keycloakProvisioningPort;
    private final GenerateurMotDePasse generateur;
    private final UserManagementEnginePort droits;
    private final CircuitReferentielBudgetaire circuit;
    private final MakerCheckerRequestJpaRepo demandes;
    private final MotsDePasseProvisoires motsDePasseProvisoires;
    private final NotificationService notificationService;
    private final Clock horloge;

    /**
     * Remet un mot de passe provisoire, ou en demande la remise pour un compte
     * sensible.
     *
     * @param id identifiant ERP du compte
     * @return {@code REMIS} avec le mot de passe, ou {@code SOUMIS} avec la demande
     */
    @Transactional
    public RemiseMotDePasseOutput remettre(UUID id) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        UtilisateurEntity compte = userRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Compte introuvable."));
        refuserSurSonPropreCompte(compte, "demander");
        exigerJamaisActive(compte);

        List<String> sensibles = ComptesSensibles.permissionsSensibles(droits.resolveEffectivePermissions(id));
        if (sensibles.isEmpty()) {
            prevenirTitulaire(compte, nomDe(utilsService.getCurrentUserIdOrNull()), null);
            String motDePasse = tirerEtPoser(compte);
            log.info("Mot de passe provisoire remis pour le compte {} par {}", id, utilsService.getCurrentUserIdOrNull());
            return new RemiseMotDePasseOutput(StatutRemise.REMIS, id, compte.getUsername(), motDePasse, false, null);
        }

        circuit.refuserSiDemandeEnAttente(MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE, id, "DEMANDE_EN_ATTENTE",
                "Une remise de mot de passe pour ce compte attend déjà sa validation : faites-la trancher d'abord.");
        Map<String, Object> charge = new HashMap<>();
        charge.put(USERNAME, compte.getUsername());
        UUID requestId = circuit.soumettre(MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE, id, charge,
                MakerCheckerOperationType.UPDATE);
        log.info("Remise du mot de passe du compte sensible {} soumise (demande {}) : {}", id, requestId, sensibles);
        return new RemiseMotDePasseOutput(StatutRemise.SOUMIS, id, compte.getUsername(), null, false, requestId);
    }

    /**
     * Tranche une demande de remise. Validée, ses règles sont rejouées (le
     * compte a pu s'activer entre-temps), puis le mot de passe est tiré.
     *
     * @return {@code REMIS} (mot de passe rendu ou envoyé), ou {@code REJETE}
     */
    @Transactional
    public RemiseMotDePasseOutput decider(UUID requestId, MakerCheckerStatus decision, String notes) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
        CircuitReferentielBudgetaire.DecisionOuverte ouverte = circuit.ouvrirDecision(
                MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE, requestId, decision, notes,
                "Demande de remise de mot de passe introuvable : " + requestId + ".");
        MakerCheckerRequestEntity demande = ouverte.demande();
        UUID compteId = uuidOuRien(demande.getEntityPk());

        if (!ouverte.acceptee()) {
            // Un rejet ne dépend pas du compte : il doit rester possible même si le compte a disparu.
            circuit.cloturer(ouverte, notes);
            log.info("Remise du mot de passe du compte {} rejetée (demande {})", compteId, requestId);
            Object username = demande.getPayload() == null ? null : demande.getPayload().get(USERNAME);
            return new RemiseMotDePasseOutput(StatutRemise.REJETE, compteId, username == null ? null : username.toString(),
                    null, false, requestId);
        }

        UtilisateurEntity compte = (compteId == null ? Optional.<UtilisateurEntity>empty() : userRepository.findById(compteId))
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Le compte visé par cette demande n'existe plus : rejetez-la."));
        refuserSurSonPropreCompte(compte, "valider");
        exigerJamaisActive(compte);
        // La demande est close avant l'appel à Keycloak : si celui-ci échoue, la transaction annule la
        // clôture et la demande reste à trancher. L'inverse laisserait un mot de passe posé sans demande close.
        circuit.cloturer(ouverte, notes);
        prevenirTitulaire(compte, nomDe(uuidOuRien(demande.getMakerId())), nomDe(utilsService.getCurrentUserIdOrNull()));
        String motDePasse = tirerEtPoser(compte);
        log.info("Remise du mot de passe du compte sensible {} validée par {} (demande {})", compteId,
                ouverte.validateur(), requestId);
        String adresse = compte.getEmail();
        if (adresse != null && !adresse.isBlank()) {
            motsDePasseProvisoires.envoyer(adresse, nomComplet(compte), compte.getUsername(), motDePasse);
            return new RemiseMotDePasseOutput(StatutRemise.REMIS, compteId, compte.getUsername(), null, true, requestId);
        }
        return new RemiseMotDePasseOutput(StatutRemise.REMIS, compteId, compte.getUsername(), motDePasse, false,
                requestId);
    }

    /**
     * Demandes de remise que l'appelant peut trancher : les siennes sont
     * écartées, il ne pourrait que se les voir refuser.
     */
    @Transactional(readOnly = true)
    public PageRecord<DemandeRemiseMotDePasseOutput> aValider(Pageable pageable) {
        utilsService.hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
        String moi = utilsService.getCurrentUserData().userId();
        return CircuitReferentielBudgetaire.versPageRecord(demandes
                .findAllByEntityNameAndStatusAndMakerIdNot(MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE,
                        MakerCheckerStatus.PENDING, moi,
                        CircuitReferentielBudgetaire.page(pageable, Sort.by(Sort.Direction.DESC, "createdAt")))
                .map(this::versSortie));
    }

    // ─── Règles ─────────────────────────────────────────────────────────────

    /**
     * Personne ne remet le mot de passe de son propre compte, ni n'en valide
     * la remise. Un compte connecté a déjà défini son mot de passe, si bien
     * que la règle d'activation suffit aujourd'hui ; celle-ci reste explicite
     * pour ne pas dépendre de cet enchaînement.
     */
    private void refuserSurSonPropreCompte(UtilisateurEntity compte, String action) {
        UUID moi = utilsService.getCurrentUserIdOrNull();
        if (moi != null && moi.equals(compte.getId())) {
            throw new ConflitMetierException("REMISE_SUR_SOI_INTERDITE",
                    "Vous ne pouvez pas " + action + " la remise du mot de passe de votre propre compte.");
        }
    }

    private void exigerJamaisActive(UtilisateurEntity compte) {
        if (!keycloakProvisioningPort.motDePasseADefinir(compte.getIam().toString())) {
            throw new ConflitMetierException("COMPTE_DEJA_ACTIVE",
                    "Ce compte a déjà défini son mot de passe : il n'a plus de mot de passe provisoire.");
        }
    }

    private String tirerEtPoser(UtilisateurEntity compte) {
        String motDePasse = generateur.generer();
        keycloakProvisioningPort.remettreMotDePasseProvisoire(compte.getIam().toString(), motDePasse);
        return motDePasse;
    }

    // ─── Avis au titulaire ──────────────────────────────────────────────────

    /**
     * Prévient le titulaire qu'un mot de passe provisoire lui a été remis, par
     * qui et quand. Sans le mot de passe : l'avis sert à repérer une remise
     * qu'il n'a pas demandée.
     *
     * <p>Appelé dans la transaction et avant Keycloak : la notification passe
     * par l'outbox, qui ne publie qu'après validation. Une remise annulée
     * n'envoie donc pas d'avis, et un avis impossible à enregistrer fait échouer
     * la remise avant qu'aucun mot de passe ne soit posé. Appelée depuis
     * {@code afterCommit}, l'écriture rejoindrait une transaction déjà close et
     * se perdrait sans erreur.
     */
    private void prevenirTitulaire(UtilisateurEntity compte, String auteur, String valideur) {
        String quand = HORODATAGE.format(horloge.instant());
        String corps = "Un mot de passe provisoire a été remis pour votre compte " + compte.getUsername()
                + " le " + quand
                + (auteur == null ? "" : ", à la demande de " + auteur)
                + (valideur == null ? "" : ", validée par " + valideur)
                + ". Il vous est transmis séparément ; vous choisirez votre propre mot de passe à la première connexion. "
                + "Si vous n'êtes pas à l'origine de cette demande, prévenez la Cellule Informatique.";
        notificationService.notifierEmailEtSms(compte, null,
                "[ERP SODEPA - Sécurité] Mot de passe provisoire remis", corps, EVENEMENT,
                "UTILISATEUR", compte.getId().toString());
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    private DemandeRemiseMotDePasseOutput versSortie(MakerCheckerRequestEntity d) {
        UUID compteId = uuidOuRien(d.getEntityPk());
        Optional<UtilisateurEntity> compte = compteId == null ? Optional.empty() : userRepository.findById(compteId);
        Object usernameDemande = d.getPayload() == null ? null : d.getPayload().get(USERNAME);
        return new DemandeRemiseMotDePasseOutput(
                d.getId(),
                compteId,
                compte.map(UtilisateurEntity::getUsername).orElse(usernameDemande == null ? null : usernameDemande.toString()),
                compte.map(MotDePasseProvisoireAdapter::nomComplet).orElse(null),
                compte.map(c -> c.getEmail() != null && !c.getEmail().isBlank()).orElse(false),
                compteId == null ? List.of()
                        : ComptesSensibles.permissionsSensibles(droits.resolveEffectivePermissions(compteId)),
                d.getMakerId(),
                nomDe(uuidOuRien(d.getMakerId())),
                d.getCreatedAt(),
                d.getExpiredAt());
    }

    private String nomDe(UUID compteId) {
        return compteId == null ? null : userRepository.findById(compteId)
                .map(c -> Optional.ofNullable(nomComplet(c)).orElse(c.getUsername()))
                .orElse(null);
    }

    private static String nomComplet(UtilisateurEntity compte) {
        return CircuitReferentielBudgetaire.nomComplet(compte);
    }

    private static UUID uuidOuRien(String valeur) {
        try {
            return valeur == null ? null : UUID.fromString(valeur);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
