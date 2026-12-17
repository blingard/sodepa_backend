package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilCompte;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilFonctionnel;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilPoste;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationRegleSod;
import com.sodepa.erp.share.CodeSequenceService;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.application.ProfilsSousControle;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.authorisation.presentation.requests.DemandeProfilFonctionnelRequest;
import com.sodepa.erp.authorisation.presentation.requests.DemandeRegleSodRequest;
import com.sodepa.erp.authorisation.presentation.responses.DemandeProfilFonctionnelOutput;
import com.sodepa.erp.authorisation.presentation.responses.DemandeRegleSodOutput;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.share.FileStorageService;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEngine;
import com.sodepa.erp.workflow.application.WorkflowService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * #221, lot 4.6 : les deux circuits de #218 sur un vrai PostgreSQL, avec le
 * service IAM, le circuit maker-checker et le calcul des droits réels. Les
 * tests de #218 passaient tous par des doublures.
 *
 * <p>Sont doublés ce qui sort de la base : le moteur de workflow (qui écrit
 * ici une vraie ligne dans {@code maker_checker_requests}), la lecture de
 * l'utilisateur dans le jeton, les notifications et le stockage.</p>
 */
@Import({
        CircuitsIamIntegrationTest.HorlogeDeTest.class,
        CircuitReferentielBudgetaire.class,
        ProfilsSousControle.class,
        IamGouvernanceService.class,
        UserManagementEngine.class,
        ControleCreation.class,
        RegleCreationProfilCompte.class,
        RegleCreationProfilPoste.class,
        RegleCreationProfilFonctionnel.class,
        RegleCreationRegleSod.class,
        GenerateurDeCodes.class,
        CodeSequenceService.class,
})
class CircuitsIamIntegrationTest extends PostgresIntegrationTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-07T09:00:00Z");
    private static final String AUTEUR = "33333333-3333-3333-3333-333333333333";
    private static final String VALIDATEUR = "44444444-4444-4444-4444-444444444444";

    @TestConfiguration(proxyBeanMethods = false)
    static class HorlogeDeTest {
        @Bean
        Clock horlogeDeTest() {
            return Clock.fixed(MAINTENANT, ZoneId.of("Africa/Douala"));
        }
    }

    @MockitoBean
    private WorkflowService workflowService;
    @MockitoBean
    private UtilsService utilsService;
    @MockitoBean
    private NotificationService notificationService;
    @MockitoBean
    private FileStorageService fileStorageService;

    @Autowired
    private ProfilsSousControle controle;
    @Autowired
    private UserManagementEngine droits;
    @Autowired
    private MakerCheckerRequestJpaRepo demandes;
    @Autowired
    private ProfilFonctionnelRepository profils;
    @Autowired
    private RegleSodRepository regles;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbc;

    private String utilisateurCourant;
    private UtilisateurEntity consultant;

    @BeforeEach
    void preparer() {
        connecte(AUTEUR);
        when(utilsService.getCurrentUserData()).thenAnswer(i -> new UserData("u", "Test", utilisateurCourant, Set.of(),
                "test@sodepa.cm", Set.of(), "session", "jwt", "iam", Set.of(), false));
        when(utilsService.getCurrentUserIdOrNull()).thenAnswer(i -> UUID.fromString(utilisateurCourant));
        org.mockito.stubbing.Answer<UUID> enregistrer = i -> demandes.save(MakerCheckerRequestEntity.builder()
                .id(UUID.randomUUID()).entityName(i.getArgument(0)).entityPk(i.getArgument(1))
                .payload(i.<Map<String, Object>>getArgument(2)).checkerOperationType(i.getArgument(3))
                .makerId(utilisateurCourant).status(MakerCheckerStatus.PENDING).createdAt(MAINTENANT)
                .expiredAt(MAINTENANT.plus(30, ChronoUnit.DAYS)).build()).getId();
        when(workflowService.submitChange(any(MakerCheckerEntityName.class), anyString(), anyMap(),
                any(MakerCheckerOperationType.class))).thenAnswer(enregistrer);
        // Une création contrôlée part avec sa clé de doublon.
        when(workflowService.submitChange(any(MakerCheckerEntityName.class), anyString(), anyMap(),
                any(MakerCheckerOperationType.class), any(), any())).thenAnswer(enregistrer);
        doAnswer(i -> {
            MakerCheckerRequestEntity demande = demandes.findById(i.getArgument(0)).orElseThrow();
            demande.setStatus(i.getArgument(1));
            demande.setNotes(i.getArgument(2));
            demande.setCheckerId(i.getArgument(3));
            demande.setDecidedAt(MAINTENANT);
            demandes.save(demande);
            return null;
        }).when(workflowService).update(any(UUID.class), any(MakerCheckerStatus.class), any(), anyString());

        consultant = UtilisateurEntity.builder().id(UUID.randomUUID()).username("m.ewane").nom("Ewane").prenom("Marthe")
                .email("m.ewane@cabinet.cm").iam(UUID.randomUUID()).actif(true).natureCompte(NatureCompte.HORS_EMPLOYE)
                .build();
        em.persist(consultant);
        ProfilFonctionnelEntity audit = ProfilFonctionnelEntity.builder().code("PROFIL_AUDIT_IT").libelle("Audit externe")
                .permissions(Set.of(Permissions.GET_FULL_USER_INFO)).actif(true).build();
        em.persist(audit);
        em.persist(AffectationProfilUtilisateurEntity.builder().utilisateurId(consultant.getId()).profil(audit)
                .dateDebut(LocalDate.now().minusDays(1)).actif(true).build());
        em.persist(RegleSodEntity.builder().codeRegle("SOD-IT-SOCLE").libelle("Tiers : création contre validation")
                .typeIncompatibilite("PERMISSION_VS_PERMISSION").elementA(Permissions.INIT_CREATE_TIERS.name())
                .elementB(Permissions.VALIDATE_OR_REJECT_TIERS.name()).regleGestionRef("RG-REF-020")
                .bloquant(true).socle(true).actif(true).build());
        em.flush();
    }

    private void connecte(String utilisateur) {
        utilisateurCourant = utilisateur;
    }

    private Set<Permissions> droitsDuConsultant() {
        em.flush();
        em.clear();
        return droits.resolveEffectivePermissions(consultant.getId());
    }

    @Test
    @DisplayName("profil : soumis sans effet, l'auteur ne valide pas, le valideur voit le contenu puis valide, le porteur reçoit le droit")
    void circuitDuProfil() {
        SubmissionOutput soumise = controle.demanderProfilFonctionnel(new DemandeProfilFonctionnelRequest("profil_audit_it",
                "Audit externe", null, null, false, Set.of(Permissions.GET_FULL_USER_INFO, Permissions.GET_BUDGET_LIGNE_INFO), null));

        assertEquals(Set.of(Permissions.GET_FULL_USER_INFO), droitsDuConsultant(), "rien n'est accordé avant la validation");
        assertTrue(controle.profilsFonctionnelsAValider(PageRequest.of(0, 20)).content().isEmpty(),
                "l'auteur ne voit pas sa propre demande");

        connecte(VALIDATEUR);
        List<DemandeProfilFonctionnelOutput> file = controle.profilsFonctionnelsAValider(PageRequest.of(0, 20)).content();
        assertEquals(1, file.size());
        DemandeProfilFonctionnelOutput vue = file.get(0);
        assertEquals(List.of("GET_BUDGET_LIGNE_INFO"), vue.permissionsAjoutees());
        assertEquals(List.of(), vue.permissionsRetirees());
        assertEquals(1, vue.porteursDirects());

        connecte(AUTEUR);
        assertThrows(ConflitMetierException.class,
                () -> controle.deciderProfilFonctionnel(soumise.requestId(), MakerCheckerStatus.ACCEPTED, null));

        connecte(VALIDATEUR);
        controle.deciderProfilFonctionnel(soumise.requestId(), MakerCheckerStatus.ACCEPTED, "vu");

        assertEquals(Set.of(Permissions.GET_FULL_USER_INFO, Permissions.GET_BUDGET_LIGNE_INFO), droitsDuConsultant());
        assertEquals(MakerCheckerStatus.ACCEPTED, demandes.findById(soumise.requestId()).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("règle SoD : création validée ; rétrogradation et modification d'une règle socle refusées, à la soumission comme à la validation")
    void circuitDesRegles() {
        // Création : sans code, attribué à la validation (RS-AAAA-NNNN).
        SubmissionOutput creation = controle.demanderRegleSod(new DemandeRegleSodRequest(null, "Saisie contre validation",
                null, "init_update_user", "VALIDATE_OR_REJECT_USER", "RG-REF-021", "Compte créé et validé seul", true, null));
        connecte(VALIDATEUR);
        DemandeRegleSodOutput vue = controle.reglesSodAValider(PageRequest.of(0, 20)).content().get(0);
        assertEquals("INIT_UPDATE_USER", vue.proposition().elementA());
        assertEquals("PERMISSION_VS_PERMISSION", vue.proposition().typeIncompatibilite());
        assertNull(vue.actuel());
        controle.deciderRegleSod(creation.requestId(), MakerCheckerStatus.ACCEPTED, null);
        RegleSodEntity creee = regles.findAll().stream()
                .filter(r -> "Saisie contre validation".equals(r.getLibelle())).findFirst().orElseThrow();
        String code = creee.getCodeRegle();
        assertTrue(code.matches("RS-\\d{4}-\\d{4,}"), code);
        assertTrue(creee.isBloquant());

        connecte(AUTEUR);
        ConflitMetierException retrogradation = assertThrows(ConflitMetierException.class, () -> controle.demanderRegleSod(
                new DemandeRegleSodRequest(code, "Saisie contre validation", null, "INIT_UPDATE_USER",
                        "VALIDATE_OR_REJECT_USER", "RG-REF-021", null, false, null)));
        assertEquals("RETROGRADATION_REGLE_SOD_INTERDITE", retrogradation.getCode());

        ConflitMetierException socle = assertThrows(ConflitMetierException.class, () -> controle.demanderRegleSod(
                new DemandeRegleSodRequest("SOD-IT-SOCLE", "Tiers", null, "INIT_CREATE_TIERS",
                        "GET_FULL_USER_INFO", "RG-REF-020", null, true, null)));
        assertEquals("REGLE_SOD_SOCLE_INALTERABLE", socle.getCode());

        // Une règle devenue socle entre la soumission et la validation : le contrôle est rejoué.
        SubmissionOutput modification = controle.demanderRegleSod(new DemandeRegleSodRequest(code,
                "Saisie contre validation", null, "INIT_UPDATE_USER", "GET_FULL_USER_INFO", "RG-REF-021", null, true, null));
        em.flush();
        jdbc.update("UPDATE iam_matrice_sod SET socle = TRUE WHERE code_regle = ?", code);
        em.clear();
        connecte(VALIDATEUR);
        assertThrows(ConflitMetierException.class,
                () -> controle.deciderRegleSod(modification.requestId(), MakerCheckerStatus.ACCEPTED, null));
        assertEquals("VALIDATE_OR_REJECT_USER", jdbc.queryForObject(
                "SELECT element_b FROM iam_matrice_sod WHERE code_regle = ?", String.class, code));
    }

    @Test
    @DisplayName("la colonne socle vient du changelog 55.0 : non nulle, fausse par défaut")
    void colonneSocle() {
        Map<String, Object> colonne = jdbc.queryForMap("SELECT is_nullable, column_default FROM information_schema.columns "
                + "WHERE table_name = 'iam_matrice_sod' AND column_name = 'socle'");
        assertEquals("NO", colonne.get("is_nullable"));
        assertEquals("false", colonne.get("column_default"));
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM databasechangelog WHERE id = '55.0-01-regle-sod-socle'", Integer.class));
    }
}
