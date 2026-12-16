package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity.Statut;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.messagerie.spi.ServeurMessageriePort;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Cycle de vie des boîtes professionnelles : l'ERP les prépare avec le compte
 * de l'employé, puis les crée sur le serveur de mail, hors de la transaction
 * qui a créé le compte : un serveur de mail en panne ne bloque pas un
 * recrutement, la boîte est retentée jusqu'à ce qu'elle existe.
 *
 * <p>Chaque boîte a son propre mot de passe d'application, généré ici, connu
 * du seul ERP et gardé chiffré : il n'ouvre qu'elle.</p>
 */
@Slf4j
@Service
public class BoitesMessagerie {

    private static final SecureRandom ALEA = new SecureRandom();
    private static final int TENTATIVES_MAX = 20;

    private final BoiteMessagerieRepository boites;
    private final UserRepository utilisateurs;
    private final AdressesMessagerie adresses;
    private final ChiffrementSecrets chiffrement;
    private final MessagerieProperties proprietes;
    private final ObjectProvider<ServeurMessageriePort> serveur;
    private final ObjectProvider<KeycloakProvisioningPort> keycloak;
    private final UtilsService utilsService;
    private final TransactionTemplate transactionSeparee;

    @PersistenceContext
    private EntityManager em;

    public BoitesMessagerie(BoiteMessagerieRepository boites, UserRepository utilisateurs, AdressesMessagerie adresses,
                            ChiffrementSecrets chiffrement, MessagerieProperties proprietes,
                            ObjectProvider<ServeurMessageriePort> serveur,
                            ObjectProvider<KeycloakProvisioningPort> keycloak, UtilsService utilsService,
                            PlatformTransactionManager transactions) {
        this.boites = boites;
        this.utilisateurs = utilisateurs;
        this.adresses = adresses;
        this.chiffrement = chiffrement;
        this.proprietes = proprietes;
        this.serveur = serveur;
        this.keycloak = keycloak;
        this.utilsService = utilsService;
        this.transactionSeparee = new TransactionTemplate(transactions);
        this.transactionSeparee.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Prépare la boîte d'un compte d'employé, dans la transaction qui crée le
     * compte ; elle est créée sur le serveur de mail juste après la
     * validation, ou au plus tard au passage suivant du provisionnement.
     * L'adresse de la boîte est l'e-mail du compte.
     */
    @Transactional
    public BoiteMessagerieEntity preparerBoitePersonnelle(UtilisateurEntity compte) {
        Optional<BoiteMessagerieEntity> existante = boites.findByUtilisateurId(compte.getId());
        if (existante.isPresent()) {
            return existante.get();
        }
        if (!adresses.professionnelle(compte.getEmail())) {
            throw new ConflitMetierException("ADRESSE_HORS_DOMAINE",
                    "Le compte " + compte.getUsername() + " n'a pas d'adresse professionnelle @" + adresses.domaine() + ".");
        }
        Instant maintenant = Instant.now();
        BoiteMessagerieEntity boite = boites.save(BoiteMessagerieEntity.builder()
                .id(UUID.randomUUID())
                .adresse(compte.getEmail().trim().toLowerCase())
                .type(BoiteMessagerieEntity.Type.PERSONNELLE)
                .utilisateurId(compte.getId())
                .nomAffiche(nomComplet(compte))
                .statut(Statut.A_CREER)
                .quotaMo(proprietes.getQuotaMo())
                .dateCreation(maintenant)
                .dateModification(maintenant)
                .build());
        provisionnerApresValidation(boite.getId());
        return boite;
    }

    /**
     * Crée la boîte sur le serveur de mail une fois la transaction en cours
     * validée ; sans transaction, le provisionnement périodique s'en charge.
     */
    public void provisionnerApresValidation(UUID id) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    provisionnerSansEchec(id);
                }
            });
        }
    }

    /** Crée sur le serveur de mail les boîtes préparées, et retente celles en erreur. */
    @Scheduled(fixedDelayString = "${sodepa.messagerie.delai-provisionnement-ms:60000}", initialDelay = 30_000)
    @SchedulerLock(name = "messagerieProvisionnement", lockAtMostFor = "PT5M", lockAtLeastFor = "PT5S")
    public void provisionnerLesBoitesEnAttente() {
        if (serveur.getIfAvailable() == null) {
            return;
        }
        for (BoiteMessagerieEntity b : boites.findTop50ByStatutInOrderByDateModificationAsc(
                EnumSet.of(Statut.A_CREER, Statut.EN_ERREUR))) {
            if (b.getTentatives() < TENTATIVES_MAX) {
                provisionnerSansEchec(b.getId());
            }
        }
    }

    /** Retente tout de suite la création d'une boîte, à la demande d'un administrateur. */
    public BoiteMessagerieEntity reessayer(UUID id) {
        utilsService.hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        BoiteMessagerieEntity boite = boites.findById(id)
                .orElseThrow(() -> new ConflitMetierException("BOITE_INCONNUE", "Boîte de messagerie inconnue."));
        if (boite.getStatut() != Statut.A_CREER && boite.getStatut() != Statut.EN_ERREUR) {
            return boite;
        }
        transactionSeparee.executeWithoutResult(s -> boites.findById(id).ifPresent(b -> {
            b.setTentatives(0);
            b.setDateModification(Instant.now());
        }));
        provisionnerSansEchec(id);
        return boites.findById(id).orElseThrow();
    }

    /**
     * Dote d'une boîte chaque compte lié à un employé qui n'en a pas encore.
     * Un compte dont l'e-mail n'est pas professionnel reçoit l'adresse
     * proposée pour son nom, dans l'ERP comme dans Keycloak.
     */
    public Dotation doterLesComptesExistants() {
        utilsService.hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        return doterTousLesComptes();
    }

    /**
     * La même dotation, pour le peuplement de démonstration : il vide la base
     * à chaque démarrage, boîtes comprises, alors que leurs comptes restent sur
     * le serveur de mail. Personne n'est connecté à ce moment-là, d'où l'absence
     * de contrôle de permission ; seul le système l'appelle, une fois les
     * comptes semés validés en base. Chaque boîte reçoit un nouveau mot de
     * passe d'application, ses mails sont conservés.
     */
    public Dotation doterApresPeuplement() {
        Dotation dotation = doterTousLesComptes();
        log.info("Messagerie : {} boîte(s) préparée(s) pour {} compte(s) d'employé après peuplement{}",
                dotation.boitesPreparees(), dotation.comptesEmployes(),
                dotation.echecs().isEmpty() ? "." : ", " + dotation.echecs().size() + " échec(s).");
        return dotation;
    }

    private Dotation doterTousLesComptes() {
        List<UUID> comptes = em.createQuery(
                "SELECT e.utilisateur.id FROM EmployeEntity e WHERE e.utilisateur IS NOT NULL", UUID.class)
                .getResultList();
        int preparees = 0;
        List<String> adressesChangees = new ArrayList<>();
        List<String> echecs = new ArrayList<>();
        for (UUID compteId : comptes) {
            if (boites.findByUtilisateurId(compteId).isPresent()) {
                continue;
            }
            try {
                String changee = transactionSeparee.execute(s -> doter(compteId));
                preparees++;
                if (changee != null) {
                    adressesChangees.add(changee);
                }
            } catch (RuntimeException e) {
                log.warn("Dotation en boîte impossible pour le compte {} : {}", compteId, e.getMessage());
                echecs.add(compteId + " : " + e.getMessage());
            }
        }
        return new Dotation(comptes.size(), preparees, adressesChangees, echecs);
    }

    /** Ce qu'a fait une dotation des comptes existants. */
    public record Dotation(int comptesEmployes, int boitesPreparees, List<String> adressesChangees,
                           List<String> echecs) {
    }

    public List<BoiteMessagerieEntity> lister() {
        utilsService.hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        return boites.findAllByOrderByAdresseAsc();
    }

    /** Mot de passe d'application de la boîte, pour l'ouvrir ; jamais exposé hors du backend. */
    public String secretDe(BoiteMessagerieEntity boite) {
        return chiffrement.dechiffrer(boite.getSecretChiffre());
    }

    /** @return {@code ancienne → nouvelle} si l'adresse du compte a changé, sinon {@code null} */
    private String doter(UUID compteId) {
        UtilisateurEntity compte = utilisateurs.findById(compteId)
                .orElseThrow(() -> new IllegalStateException("compte introuvable"));
        String changement = null;
        if (!adresses.professionnelle(compte.getEmail())) {
            String ancienne = compte.getEmail();
            String nouvelle = adresses.proposer(compte.getPrenom(), compte.getNom());
            KeycloakProvisioningPort kc = keycloak.getIfAvailable();
            if (kc != null) {
                kc.changerEmail(compte.getUsername(), nouvelle);
            }
            compte.setEmail(nouvelle);
            utilisateurs.save(compte);
            changement = ancienne + " → " + nouvelle;
        }
        preparerBoitePersonnelle(compte);
        return changement;
    }

    private void provisionnerSansEchec(UUID id) {
        try {
            transactionSeparee.executeWithoutResult(s -> provisionner(id));
        } catch (RuntimeException e) {
            log.warn("Provisionnement de la boîte {} interrompu : {}", id, e.getMessage());
        }
    }

    private void provisionner(UUID id) {
        BoiteMessagerieEntity boite = boites.findById(id).orElse(null);
        if (boite == null || (boite.getStatut() != Statut.A_CREER && boite.getStatut() != Statut.EN_ERREUR)) {
            return;
        }
        ServeurMessageriePort port = serveur.getIfAvailable();
        String obstacle = port == null ? "Aucun serveur de mail configuré (sodepa.messagerie.serveur)."
                : !chiffrement.disponible() ? "Clé de chiffrement de la messagerie absente ou invalide (MESSAGERIE_CLE)."
                : null;
        boite.setDateModification(Instant.now());
        if (obstacle != null) {
            // Rien n'a été tenté : la boîte attend la configuration, sans compter d'échec.
            boite.setDerniereErreur(obstacle);
            return;
        }
        try {
            String secret = nouveauSecret();
            port.creerBoite(boite.getAdresse(), boite.getNomAffiche(), boite.getQuotaMo(), secret);
            // Une boîte nouvelle reçoit son courrier : une redirection restée d'un départ
            // passé (base de démonstration repeuplée, par exemple) est retirée.
            port.rediriger(boite.getAdresse(), List.of());
            boite.setSecretChiffre(chiffrement.chiffrer(secret));
            boite.setStatut(Statut.ACTIVE);
            boite.setDerniereErreur(null);
            boite.setTentatives(0);
            log.info("Boîte {} créée sur {}", boite.getAdresse(), port.nom());
        } catch (RuntimeException e) {
            boite.setStatut(Statut.EN_ERREUR);
            boite.setTentatives(boite.getTentatives() + 1);
            String message = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            boite.setDerniereErreur(message.length() > 500 ? message.substring(0, 500) : message);
            log.warn("Création de la boîte {} sur {} en échec : {}", boite.getAdresse(), port.nom(), message);
        }
    }

    /** Mot de passe d'application : 32 caractères aléatoires, avec de quoi passer toute règle de complexité. */
    static String nouveauSecret() {
        byte[] octets = new byte[24];
        ALEA.nextBytes(octets);
        return "Ms7-" + Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    private static String nomComplet(UtilisateurEntity compte) {
        String nom = ((compte.getPrenom() != null ? compte.getPrenom() : "") + " "
                + (compte.getNom() != null ? compte.getNom() : "")).trim();
        return nom.isEmpty() ? compte.getUsername() : nom;
    }
}
