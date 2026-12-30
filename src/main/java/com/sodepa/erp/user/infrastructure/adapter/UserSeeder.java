package com.sodepa.erp.user.infrastructure.adapter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.inputs.MakerCheckerMessageInput;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.authentication.application.ports.MotDePasseInitial;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Seeder des comptes racines 'admin_maker' et 'admin_checker', qui servent au
 * démarrage d'une base avec l'ensemble des habilitations.
 * <p>
 * Ce sont des comptes hors employé : leurs droits viennent du profil
 * « Administration initiale » ({@link ComptesRacines}), complété à chaque
 * démarrage. L'action « Terminer l'initialisation » (ou la fin du peuplement
 * SODEPA) les désactive. Ce seeder ne les réactive pas : il le faisait à chaque
 * démarrage, ce qui rendait leur désactivation sans effet et laissait deux
 * comptes à tous les droits sur toute base. Seule exception, pour le
 * développement : {@code sodepa.seed.keep-bootstrap-roots=true}, refusé en
 * production.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Order(2)
public class UserSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final KeycloakProvisioningPort keycloakProvisioningPort;
    private final AuditEventPublisher auditEventPublisher;
    private final ObjectMapper objectMapper;
    private final Environment environment;
    private final ComptesRacines comptesRacines;

    @Value("${sodepa.seed.keep-bootstrap-roots:false}")
    private boolean keepBootstrapRoots;

    /**
     * Mot de passe des comptes semés, définitif (#219, décision D2) : sans
     * lui, chaque purge rendrait l'environnement de développement et l'AQA
     * inutilisables. Les comptes créés par l'ERP reçoivent chacun le leur.
     */
    @Value("${keycloak.default-password}")
    private String motDePasseSemis;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        UUID origin = UUID.fromString("00000000-0000-0000-0000-000000000000");
        UUID makerId = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID checkerId = UUID.fromString("00000000-0000-0000-0000-000000000002");

        // 1. Initialiser ou réactiver admin_maker
        Optional<UtilisateurEntity> optMaker = userRepository.findById(makerId);
        if (optMaker.isEmpty()) {
            try {
                UUID iamId = createKeycloakUserSafe(makerId, "admin_maker", "Admin", "Maker", "admin.maker@sodepa.com");
                UtilisateurEntity adminMaker = ComptesRacines.nouveauCompte()
                        .id(makerId)
                        .username("admin_maker")
                        .nom("Maker")
                        .prenom("Admin")
                        .email("admin.maker@sodepa.com")
                        .photoProfile("")
                        .actif(true)
                        .telephones(Set.of("+237600000001"))
                        .iam(iamId)
                        .build();
                userRepository.save(adminMaker);
                comptesRacines.preparer(adminMaker);
                log.info("Super-administrateur 'admin_maker' créé avec succès en base locale.");
                auditClickHouse(adminMaker, makerId, origin);
            } catch (Exception ex) {
                log.error("Erreur lors de la création de admin_maker : {}", ex.getMessage());
            }
        } else {
            completerCompteExistant(optMaker.get());
        }

        // 2. Initialiser ou réactiver admin_checker
        Optional<UtilisateurEntity> optChecker = userRepository.findById(checkerId);
        if (optChecker.isEmpty()) {
            try {
                UUID iam = createKeycloakUserSafe(checkerId, "admin_checker", "Admin", "Checker", "admin.checker@sodepa.com");
                UtilisateurEntity adminChecker = ComptesRacines.nouveauCompte()
                        .id(checkerId)
                        .username("admin_checker")
                        .nom("Checker")
                        .prenom("Admin")
                        .email("admin.checker@sodepa.com")
                        .photoProfile("")
                        .actif(true)
                        .telephones(Set.of("+237600000002"))
                        .iam(iam)
                        .build();

                userRepository.save(adminChecker);
                comptesRacines.preparer(adminChecker);
                log.info("Super-administrateur 'admin_checker' créé avec succès en base locale.");
                auditClickHouse(adminChecker, checkerId, origin);
            } catch (Exception ex) {
                log.error("Erreur lors de la création de admin_checker : {}", ex.getMessage());
            }
        } else {
            completerCompteExistant(optChecker.get());
        }
    }

    /**
     * Complète le profil « Administration initiale » d'un compte racine
     * existant et le lui attribue s'il ne l'a pas.
     *
     * <p>
     * Sans ce complément, une permission ajoutée au code après la création des
     * racines ne leur parviendrait jamais : sur une base conservée
     * ({@code SODEPA_PURGE_ON_STARTUP=false}), {@code admin_maker} et
     * {@code admin_checker} recevraient un 403 sur toute route récente.
     * </p>
     * <p>
     * Un compte désactivé reste désactivé, sauf réactivation demandée
     * explicitement hors production (voir l'en-tête de la classe).
     * </p>
     */
    private void completerCompteExistant(UtilisateurEntity compte) {
        comptesRacines.preparer(compte);
        if (!compte.isActif()) {
            if (!reactivationAutorisee()) {
                log.info("Compte racine '{}' désactivé : il le reste (démarrage initial terminé).", compte.getUsername());
                return;
            }
            compte.setActif(true);
            userRepository.save(compte);
            reactiverDansKeycloak(compte.getUsername());
            log.warn("Compte racine '{}' réactivé (sodepa.seed.keep-bootstrap-roots=true).", compte.getUsername());
        }
    }

    private boolean reactivationAutorisee() {
        boolean production = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> p.equalsIgnoreCase("prod") || p.equalsIgnoreCase("production"));
        return keepBootstrapRoots && !production;
    }

    private void reactiverDansKeycloak(String username) {
        try {
            keycloakProvisioningPort.setUserActive(username, true);
        } catch (Exception ex) {
            log.warn("Réactivation Keycloak de '{}' impossible : {}", username, ex.getMessage());
        }
    }

    private void auditClickHouse(UtilisateurEntity user, UUID userPk, UUID actorId) {
        try {
            auditEventPublisher.publishMakerChecker(
                    MakerCheckerMessageInput.builder()
                            .id(UUID.randomUUID())
                            .entityName(MakerCheckerEntityName.USER.name())
                            .entityPk(userPk.toString())
                            .payload(objectMapper.writeValueAsString(user))
                            .timestamp(LocalDateTime.now())
                            .maker_id(actorId.toString())
                            .checker_id(actorId.toString())
                            .build()
            );
        } catch (Exception e) {
            log.debug("Audit ClickHouse ignoré pour {} : {}", user.getUsername(), e.getMessage());
        }
    }

    private UUID createKeycloakUserSafe(UUID id, String username, String firstName, String lastName, String email) {
        try {
            log.info("Provisionnement de l'administrateur '{}' dans Keycloak...", username);
            return keycloakProvisioningPort.createKeycloakUser(id, username, email, firstName, lastName, true,
                    MotDePasseInitial.definitif(motDePasseSemis));
        } catch (Exception e) {
            log.warn("Keycloak non joignable pour '{}' (repli sur ID local) : {}", username, e.getMessage());
            return id;
        }
    }
}
