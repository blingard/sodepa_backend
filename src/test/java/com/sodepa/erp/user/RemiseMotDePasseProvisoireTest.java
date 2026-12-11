package com.sodepa.erp.user;

import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.authentication.infrastructure.adapter.MotsDePasseProvisoires;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.password.GenerateurMotDePasse;
import com.sodepa.erp.user.application.outputs.DemandeRemiseMotDePasseOutput;
import com.sodepa.erp.user.application.outputs.RemiseMotDePasseOutput;
import com.sodepa.erp.user.application.outputs.RemiseMotDePasseOutput.StatutRemise;
import com.sodepa.erp.user.infrastructure.adapter.MotDePasseProvisoireAdapter;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Remise d'un mot de passe provisoire à un compte jamais activé : directe pour
 * un compte ordinaire (#219), sous quatre yeux pour un compte sensible (#224).
 * Le titulaire est prévenu, sans le mot de passe.
 */
class RemiseMotDePasseProvisoireTest {

    private static final String MOT_DE_PASSE = "Neuf#Provisoire8";

    private final UserRepository comptes = mock(UserRepository.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final KeycloakProvisioningPort keycloak = mock(KeycloakProvisioningPort.class);
    private final GenerateurMotDePasse generateur = mock(GenerateurMotDePasse.class);
    private final UserManagementEnginePort droits = mock(UserManagementEnginePort.class);
    private final CircuitReferentielBudgetaire circuit = mock(CircuitReferentielBudgetaire.class);
    private final MakerCheckerRequestJpaRepo demandes = mock(MakerCheckerRequestJpaRepo.class);
    private final MotsDePasseProvisoires envoi = mock(MotsDePasseProvisoires.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final MotDePasseProvisoireAdapter adaptateur = new MotDePasseProvisoireAdapter(comptes, utils, keycloak,
            generateur, droits, circuit, demandes, envoi, notifications,
            Clock.fixed(Instant.parse("2026-12-08T09:30:00Z"), ZoneId.of("Africa/Douala")));

    private final UUID auteur = UUID.randomUUID();
    private final UUID valideur = UUID.randomUUID();
    private final UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID())
            .iam(UUID.randomUUID()).username("m.ewane").prenom("Marie").nom("Ewane")
            .natureCompte(NatureCompte.EMPLOYE).actif(true).build();

    @BeforeEach
    void preparer() {
        when(comptes.findById(compte.getId())).thenReturn(Optional.of(compte));
        when(comptes.findById(auteur)).thenReturn(Optional.of(UtilisateurEntity.builder().id(auteur)
                .username("a.admin").prenom("Alain").nom("Admin").build()));
        when(comptes.findById(valideur)).thenReturn(Optional.of(UtilisateurEntity.builder().id(valideur)
                .username("v.valide").prenom("Véra").nom("Valide").build()));
        when(keycloak.motDePasseADefinir(compte.getIam().toString())).thenReturn(true);
        when(generateur.generer()).thenReturn(MOT_DE_PASSE);
        connecte(auteur);
    }

    private void connecte(UUID utilisateur) {
        when(utils.getCurrentUserIdOrNull()).thenReturn(utilisateur);
        when(utils.getCurrentUserData()).thenReturn(new UserData("u", "U", utilisateur.toString(), Set.of(), null,
                Set.of(), "s", "j", UUID.randomUUID().toString(), Set.of()));
    }

    private void droitsDuCompte(Permissions... permissions) {
        when(droits.resolveEffectivePermissions(compte.getId())).thenReturn(Set.of(permissions));
    }

    private String avisEnvoye() {
        ArgumentCaptor<String> corps = ArgumentCaptor.forClass(String.class);
        verify(notifications).notifierEmailEtSms(eq(compte), isNull(), anyString(), corps.capture(),
                eq("COMPTE_MOT_DE_PASSE_PROVISOIRE_REMIS"), eq("UTILISATEUR"), eq(compte.getId().toString()));
        return corps.getValue();
    }

    @Nested
    @DisplayName("compte ordinaire : remise directe")
    class CompteOrdinaire {

        @Test
        @DisplayName("nouveau mot de passe provisoire, rendu une fois, titulaire prévenu sans le mot de passe")
        void remiseDirecte() {
            droitsDuCompte(Permissions.GET_FULL_USER_INFO);

            RemiseMotDePasseOutput sortie = adaptateur.remettre(compte.getId());

            assertEquals(StatutRemise.REMIS, sortie.statut());
            assertEquals("m.ewane", sortie.username());
            assertEquals(MOT_DE_PASSE, sortie.motDePasseProvisoire());
            assertFalse(sortie.envoyeParCourriel());
            verify(keycloak).remettreMotDePasseProvisoire(compte.getIam().toString(), MOT_DE_PASSE);
            verifyNoInteractions(circuit);
            assertFalse(sortie.toString().contains(MOT_DE_PASSE), "le mot de passe ne doit pas aller au journal");

            String avis = avisEnvoye();
            assertTrue(avis.contains("m.ewane") && avis.contains("Alain Admin") && avis.contains("08/12/2026"), avis);
            assertFalse(avis.contains(MOT_DE_PASSE), "l'avis ne contient jamais le mot de passe");
        }

        @Test
        @DisplayName("avis impossible à enregistrer : la remise échoue avant Keycloak")
        void avisEnEchec() {
            droitsDuCompte(Permissions.GET_FULL_USER_INFO);
            when(notifications.notifierEmailEtSms(any(), any(), anyString(), anyString(), anyString(), anyString(),
                    anyString())).thenThrow(new IllegalStateException("base indisponible"));

            assertThrows(IllegalStateException.class, () -> adaptateur.remettre(compte.getId()));
            verify(keycloak, never()).remettreMotDePasseProvisoire(any(), any());
        }

        @Test
        @DisplayName("compte déjà activé : 409 COMPTE_DEJA_ACTIVE, mot de passe intact")
        void compteActive() {
            when(keycloak.motDePasseADefinir(compte.getIam().toString())).thenReturn(false);

            ConflitMetierException e = assertThrows(ConflitMetierException.class, () -> adaptateur.remettre(compte.getId()));
            assertEquals("COMPTE_DEJA_ACTIVE", e.getCode());
            verify(keycloak, never()).remettreMotDePasseProvisoire(any(), any());
            verifyNoInteractions(notifications);
        }

        @Test
        @DisplayName("compte inconnu : 404")
        void compteInconnu() {
            UUID inconnu = UUID.randomUUID();
            when(comptes.findById(inconnu)).thenReturn(Optional.empty());
            assertThrows(RessourceIntrouvableException.class, () -> adaptateur.remettre(inconnu));
            verifyNoInteractions(keycloak);
        }

        @Test
        @DisplayName("sans INIT_UPDATE_USER : refus avant toute lecture")
        void sansHabilitation() {
            doThrow(new AccesRefuseException("refusé")).when(utils).hasPermission(Permissions.INIT_UPDATE_USER);
            assertThrows(AccesRefuseException.class, () -> adaptateur.remettre(compte.getId()));
            verifyNoInteractions(comptes, keycloak);
        }

        @Test
        @DisplayName("son propre compte : 409 REMISE_SUR_SOI_INTERDITE")
        void surSoi() {
            connecte(compte.getId());
            ConflitMetierException e = assertThrows(ConflitMetierException.class, () -> adaptateur.remettre(compte.getId()));
            assertEquals("REMISE_SUR_SOI_INTERDITE", e.getCode());
            verify(keycloak, never()).remettreMotDePasseProvisoire(any(), any());
        }
    }

    @Nested
    @DisplayName("compte sensible : demande tranchée par un second administrateur")
    class CompteSensible {

        private final UUID requestId = UUID.randomUUID();

        private MakerCheckerRequestEntity demande() {
            return MakerCheckerRequestEntity.builder().id(requestId)
                    .entityName(MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE).entityPk(compte.getId().toString())
                    .makerId(auteur.toString()).status(MakerCheckerStatus.PENDING)
                    .payload(Map.of("username", "m.ewane")).createdAt(Instant.now()).build();
        }

        private void ouverte(MakerCheckerStatus decision) {
            when(circuit.ouvrirDecision(eq(MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE), eq(requestId), eq(decision),
                    any(), anyString())).thenReturn(new CircuitReferentielBudgetaire.DecisionOuverte(demande(), decision,
                    valideur.toString()));
        }

        @Test
        @DisplayName("soumission : 202 SOUMIS, aucun mot de passe tiré ni posé, la charge ne contient pas de mot de passe")
        void soumission() {
            droitsDuCompte(Permissions.GET_FULL_USER_INFO, Permissions.VALIDATE_LIQUIDATION);
            when(circuit.soumettre(eq(MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE), eq(compte.getId()), anyMap(),
                    eq(MakerCheckerOperationType.UPDATE))).thenReturn(requestId);

            RemiseMotDePasseOutput sortie = adaptateur.remettre(compte.getId());

            assertEquals(StatutRemise.SOUMIS, sortie.statut());
            assertEquals(requestId, sortie.requestId());
            assertNull(sortie.motDePasseProvisoire());
            verify(circuit).refuserSiDemandeEnAttente(eq(MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE),
                    eq(compte.getId()), eq("DEMANDE_EN_ATTENTE"), anyString());
            @SuppressWarnings("unchecked")
            ArgumentCaptor<Map<String, Object>> charge = ArgumentCaptor.forClass(Map.class);
            verify(circuit).soumettre(any(), any(), charge.capture(), any());
            assertEquals(Map.of("username", "m.ewane"), charge.getValue());
            verify(generateur, never()).generer();
            verify(keycloak, never()).remettreMotDePasseProvisoire(any(), any());
            verifyNoInteractions(notifications);
        }

        @Test
        @DisplayName("une remise déjà en attente : refusée par le circuit, rien n'est soumis")
        void dejaEnAttente() {
            droitsDuCompte(Permissions.SIGNER_DG_APPROVISIONNEMENT);
            doThrow(new ConflitMetierException("DEMANDE_EN_ATTENTE", "déjà")).when(circuit)
                    .refuserSiDemandeEnAttente(any(), any(), anyString(), anyString());

            assertThrows(ConflitMetierException.class, () -> adaptateur.remettre(compte.getId()));
            verify(circuit, never()).soumettre(any(), any(), any(), any());
        }

        @Test
        @DisplayName("validée, compte avec adresse : mot de passe envoyé au titulaire, vu de personne d'autre")
        void valideeAvecAdresse() {
            compte.setEmail("marie.ewane@sodepa.cm");
            connecte(valideur);
            ouverte(MakerCheckerStatus.ACCEPTED);

            RemiseMotDePasseOutput sortie = adaptateur.decider(requestId, MakerCheckerStatus.ACCEPTED, null);

            assertEquals(StatutRemise.REMIS, sortie.statut());
            assertTrue(sortie.envoyeParCourriel());
            assertNull(sortie.motDePasseProvisoire(), "le valideur ne voit pas le mot de passe envoyé au titulaire");
            verify(envoi).envoyer("marie.ewane@sodepa.cm", "Marie Ewane", "m.ewane", MOT_DE_PASSE);
            verify(keycloak).remettreMotDePasseProvisoire(compte.getIam().toString(), MOT_DE_PASSE);
            verify(circuit).cloturer(any(), isNull());
            String avis = avisEnvoye();
            assertTrue(avis.contains("Alain Admin") && avis.contains("Véra Valide"), avis);
            assertFalse(avis.contains(MOT_DE_PASSE));
        }

        @Test
        @DisplayName("validée, compte sans adresse : mot de passe rendu au seul valideur")
        void valideeSansAdresse() {
            connecte(valideur);
            ouverte(MakerCheckerStatus.ACCEPTED);

            RemiseMotDePasseOutput sortie = adaptateur.decider(requestId, MakerCheckerStatus.ACCEPTED, null);

            assertEquals(MOT_DE_PASSE, sortie.motDePasseProvisoire());
            assertFalse(sortie.envoyeParCourriel());
            verifyNoInteractions(envoi);
        }

        @Test
        @DisplayName("validée alors que le compte s'est activé entre-temps : 409, rien n'est posé ni clos")
        void activeEntreTemps() {
            connecte(valideur);
            ouverte(MakerCheckerStatus.ACCEPTED);
            when(keycloak.motDePasseADefinir(compte.getIam().toString())).thenReturn(false);

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> adaptateur.decider(requestId, MakerCheckerStatus.ACCEPTED, null));
            assertEquals("COMPTE_DEJA_ACTIVE", e.getCode());
            verify(keycloak, never()).remettreMotDePasseProvisoire(any(), any());
            verify(circuit, never()).cloturer(any(), any());
        }

        @Test
        @DisplayName("rejetée : close, aucun mot de passe tiré, même si le compte a disparu")
        void rejetee() {
            connecte(valideur);
            ouverte(MakerCheckerStatus.REJECTED);
            when(comptes.findById(compte.getId())).thenReturn(Optional.empty());

            RemiseMotDePasseOutput sortie = adaptateur.decider(requestId, MakerCheckerStatus.REJECTED, "pas demandé");

            assertEquals(StatutRemise.REJETE, sortie.statut());
            assertEquals("m.ewane", sortie.username());
            verify(circuit).cloturer(any(), eq("pas demandé"));
            verify(generateur, never()).generer();
            verifyNoInteractions(keycloak, notifications, envoi);
        }

        @Test
        @DisplayName("sans VALIDATE_OR_REJECT_USER : refus avant d'ouvrir la décision")
        void decisionSansHabilitation() {
            doThrow(new AccesRefuseException("refusé")).when(utils).hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
            assertThrows(AccesRefuseException.class,
                    () -> adaptateur.decider(requestId, MakerCheckerStatus.ACCEPTED, null));
            verifyNoInteractions(circuit, keycloak);
        }

        @Test
        @DisplayName("file du valideur : ses propres demandes écartées, raison de la sensibilité et adresse connue affichées")
        void fileDuValideur() {
            connecte(valideur);
            droitsDuCompte(Permissions.VALIDATE_LIQUIDATION, Permissions.GET_FULL_USER_INFO, Permissions.INIT_UPDATE_USER);
            when(demandes.findAllByEntityNameAndStatusAndMakerIdNot(eq(MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE),
                    eq(MakerCheckerStatus.PENDING), eq(valideur.toString()), any()))
                    .thenReturn(new PageImpl<>(List.of(demande()), PageRequest.of(0, 20), 1));

            PageRecord<DemandeRemiseMotDePasseOutput> page = adaptateur.aValider(PageRequest.of(0, 20));

            DemandeRemiseMotDePasseOutput d = page.content().get(0);
            assertEquals(requestId, d.id());
            assertEquals("m.ewane", d.username());
            assertEquals("Marie Ewane", d.nomComplet());
            assertEquals("Alain Admin", d.auteurNom());
            assertFalse(d.courrielConnu());
            assertEquals(List.of("INIT_UPDATE_USER", "VALIDATE_LIQUIDATION"), d.permissionsSensibles());
        }
    }
}
