package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.application.OperationProfil;
import com.sodepa.erp.authorisation.application.ProfilsSousControle;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.presentation.responses.DemandeProfilOutput;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * #208 : attribuer ou retirer un profil à un compte, le rattacher à un poste ou
 * l'en détacher passe par le maker-checker. Une demande soumise ne donne aucun
 * droit ; l'auteur ne la valide pas ; une demande devenue invalide est refusée
 * à la validation et reste en attente, pour être rejetée.
 *
 * <p>Le circuit commun est réel : la règle des quatre yeux et la demande unique
 * par objet sont éprouvées telles quelles. Les règles métier
 * ({@link IamGouvernanceService}) sont doublées : leurs tests sont ailleurs.</p>
 */
class ProfilsSousControleTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-07T09:00:00Z");
    private static final String AUTEUR = UUID.randomUUID().toString();
    private static final String VALIDEUR = UUID.randomUUID().toString();

    private final IamGouvernanceService iam = mock(IamGouvernanceService.class);
    private final MakerCheckerRequestJpaRepo demandes = mock(MakerCheckerRequestJpaRepo.class);
    private final WorkflowService workflowService = mock(WorkflowService.class);
    private final UtilsService utilsService = mock(UtilsService.class);
    private final UserRepository utilisateurs = mock(UserRepository.class);
    private final PosteRepository postes = mock(PosteRepository.class);
    private final ProfilFonctionnelRepository profils = mock(ProfilFonctionnelRepository.class);
    private final Clock horloge = Clock.fixed(MAINTENANT, ZoneId.of("Africa/Douala"));

    private final ProfilsSousControle controle = new ProfilsSousControle(iam,
            new CircuitReferentielBudgetaire(demandes, workflowService, utilsService, utilisateurs, horloge),
            demandes, utilisateurs, postes, profils, utilsService, horloge);

    private final UUID compteId = UUID.randomUUID();
    private final UUID posteId = UUID.randomUUID();
    private final UUID requestId = UUID.randomUUID();
    private final ProfilFonctionnelEntity audit = ProfilFonctionnelEntity.builder().id(UUID.randomUUID())
            .code("PROFIL_AUDIT").libelle("Audit externe").actif(true).build();

    @BeforeEach
    void preparer() {
        connecte(AUTEUR);
        when(workflowService.submitChange(any(), anyString(), any(), any())).thenReturn(requestId);
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(anyString(), any(), any())).thenReturn(List.of());
    }

    private void connecte(String utilisateurId) {
        when(utilsService.getCurrentUserData()).thenReturn(UserData.builder().userId(utilisateurId).username("u").build());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> chargeSoumise(MakerCheckerEntityName type, UUID objet, MakerCheckerOperationType operation) {
        ArgumentCaptor<Map<String, Object>> charge = ArgumentCaptor.forClass(Map.class);
        verify(workflowService).submitChange(eq(type), eq(objet.toString()), charge.capture(), eq(operation));
        return charge.getValue();
    }

    private MakerCheckerRequestEntity enAttente(MakerCheckerEntityName type, UUID objet, Map<String, Object> charge, String auteur) {
        MakerCheckerRequestEntity demande = MakerCheckerRequestEntity.builder().id(requestId).entityName(type)
                .entityPk(objet.toString()).makerId(auteur).status(MakerCheckerStatus.PENDING).payload(new HashMap<>(charge))
                .createdAt(MAINTENANT.minus(1, ChronoUnit.HOURS)).expiredAt(MAINTENANT.plus(29, ChronoUnit.DAYS)).build();
        when(demandes.findById(requestId)).thenReturn(Optional.of(demande));
        return demande;
    }

    private static Map<String, Object> charge(OperationProfil operation, String code, Object... clesValeurs) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("operation", operation.name());
        c.put("codeProfil", code);
        for (int i = 0; i < clesValeurs.length; i += 2) {
            c.put((String) clesValeurs[i], clesValeurs[i + 1]);
        }
        return c;
    }

    @Nested
    @DisplayName("Profils d'un compte")
    class ProfilsDUnCompte {

        @Test
        @DisplayName("une attribution soumise ne donne aucun droit : les règles sont vérifiées, la demande part, rien n'est attribué")
        void attributionSoumise() {
            SubmissionOutput sortie = controle.demanderAttribution(compteId, "PROFIL_AUDIT", null, null, 2027,
                    LocalDate.of(2027, 3, 31));

            assertEquals(new SubmissionOutput(requestId, compteId), sortie);
            verify(utilsService).hasPermission(Permissions.INIT_UPDATE_USER);
            verify(iam).controlerAttribution(compteId, "PROFIL_AUDIT", LocalDate.of(2027, 3, 31));
            assertEquals(Map.of("operation", "ATTRIBUER", "codeProfil", "PROFIL_AUDIT", "exerciceAutorise", 2027,
                            "dateFin", "2027-03-31"),
                    chargeSoumise(MakerCheckerEntityName.PROFIL_COMPTE, compteId, MakerCheckerOperationType.CREATE));
            verify(iam, never()).affecterProfilAUtilisateur(any(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("une attribution que les règles refusent ne part pas")
        void attributionRefuseeNePartPas() {
            doThrow(new ConflitMetierException("PROFIL_SUR_COMPTE_EMPLOYE", "refus"))
                    .when(iam).controlerAttribution(compteId, "PROFIL_AUDIT", null);

            assertThrows(ConflitMetierException.class,
                    () -> controle.demanderAttribution(compteId, "PROFIL_AUDIT", null, null, null, null));
            verify(workflowService, never()).submitChange(any(), anyString(), any(), any());
        }

        @Test
        @DisplayName("une seconde demande sur le même compte est refusée tant que la première attend (409)")
        void uneDemandeALaFois() {
            when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                    compteId.toString(), MakerCheckerEntityName.PROFIL_COMPTE, MakerCheckerStatus.PENDING))
                    .thenReturn(List.of(MakerCheckerRequestEntity.builder().expiredAt(MAINTENANT.plusSeconds(60)).build()));

            ConflitMetierException refus = assertThrows(ConflitMetierException.class,
                    () -> controle.demanderAttribution(compteId, "PROFIL_AUDIT", null, null, null, null));
            assertEquals("DEMANDE_EN_ATTENTE", refus.getCode());
            verifyNoInteractions(iam);
        }

        @Test
        @DisplayName("le retrait se demande aussi : l'attribution reste active jusqu'à la validation")
        void retraitSoumis() {
            UUID attributionId = UUID.randomUUID();
            when(iam.controlerRetrait(compteId, attributionId)).thenReturn(AffectationProfilUtilisateurEntity.builder()
                    .id(attributionId).utilisateurId(compteId).profil(audit).actif(true).build());

            controle.demanderRetrait(compteId, attributionId);

            assertEquals(Map.of("operation", "RETIRER", "codeProfil", "PROFIL_AUDIT", "affectationId", attributionId.toString()),
                    chargeSoumise(MakerCheckerEntityName.PROFIL_COMPTE, compteId, MakerCheckerOperationType.DELETE));
            verify(iam, never()).retirerProfilDUtilisateur(any(), any());
        }

        @Test
        @DisplayName("l'auteur ne valide pas sa propre demande (409), rien n'est attribué")
        void auteurNeValidePas() {
            enAttente(MakerCheckerEntityName.PROFIL_COMPTE, compteId, charge(OperationProfil.ATTRIBUER, "PROFIL_AUDIT"), AUTEUR);

            ConflitMetierException refus = assertThrows(ConflitMetierException.class,
                    () -> controle.deciderProfilCompte(requestId, MakerCheckerStatus.ACCEPTED, null));
            assertEquals("VALIDATEUR_EST_AUTEUR", refus.getCode());
            verifyNoInteractions(iam);
            verify(workflowService, never()).update(any(), any(), any(), any());
        }

        @Test
        @DisplayName("validée par un second utilisateur, l'attribution est appliquée avec ses règles rejouées")
        void attributionValidee() {
            enAttente(MakerCheckerEntityName.PROFIL_COMPTE, compteId, charge(OperationProfil.ATTRIBUER, "PROFIL_AUDIT",
                    "exerciceAutorise", 2027, "dateFin", "2027-03-31"), AUTEUR);
            connecte(VALIDEUR);

            controle.deciderProfilCompte(requestId, MakerCheckerStatus.ACCEPTED, "Mission d'audit");

            verify(utilsService).hasPermission(Permissions.VALIDATE_OR_REJECT_USER);
            verify(iam).affecterProfilAUtilisateur(compteId, "PROFIL_AUDIT", null, null, 2027, LocalDate.of(2027, 3, 31));
            verify(workflowService).update(requestId, MakerCheckerStatus.ACCEPTED, "Mission d'audit", VALIDEUR);
        }

        @Test
        @DisplayName("devenue invalide entre-temps (compte désactivé), elle est refusée et reste en attente")
        void demandeDevenueInvalide() {
            enAttente(MakerCheckerEntityName.PROFIL_COMPTE, compteId, charge(OperationProfil.ATTRIBUER, "PROFIL_AUDIT"), AUTEUR);
            connecte(VALIDEUR);
            when(iam.affecterProfilAUtilisateur(compteId, "PROFIL_AUDIT", null, null, null, null))
                    .thenThrow(new ConflitMetierException("COMPTE_INACTIF", "Le compte est désactivé."));

            ConflitMetierException refus = assertThrows(ConflitMetierException.class,
                    () -> controle.deciderProfilCompte(requestId, MakerCheckerStatus.ACCEPTED, null));
            assertEquals("COMPTE_INACTIF", refus.getCode());
            verify(workflowService, never()).update(any(), any(), any(), any());
        }

        @Test
        @DisplayName("un rejet n'applique rien et doit être motivé")
        void rejet() {
            enAttente(MakerCheckerEntityName.PROFIL_COMPTE, compteId, charge(OperationProfil.ATTRIBUER, "PROFIL_AUDIT"), AUTEUR);
            connecte(VALIDEUR);

            RequeteInvalideException sansMotif = assertThrows(RequeteInvalideException.class,
                    () -> controle.deciderProfilCompte(requestId, MakerCheckerStatus.REJECTED, " "));
            assertEquals("MOTIF_OBLIGATOIRE", sansMotif.getCode());

            controle.deciderProfilCompte(requestId, MakerCheckerStatus.REJECTED, "Mission annulée");
            verifyNoInteractions(iam);
            verify(workflowService).update(requestId, MakerCheckerStatus.REJECTED, "Mission annulée", VALIDEUR);
        }

        @Test
        @DisplayName("un retrait validé clôt l'attribution")
        void retraitValide() {
            UUID attributionId = UUID.randomUUID();
            enAttente(MakerCheckerEntityName.PROFIL_COMPTE, compteId,
                    charge(OperationProfil.RETIRER, "PROFIL_AUDIT", "affectationId", attributionId.toString()), AUTEUR);
            connecte(VALIDEUR);

            controle.deciderProfilCompte(requestId, MakerCheckerStatus.ACCEPTED, null);

            verify(iam).retirerProfilDUtilisateur(compteId, attributionId);
        }

        @Test
        @DisplayName("une demande sur un poste ne se tranche pas par la route des comptes (404)")
        void mauvaiseRoute() {
            enAttente(MakerCheckerEntityName.PROFIL_POSTE, posteId, charge(OperationProfil.RATTACHER, "PROFIL_AUDIT"), AUTEUR);
            connecte(VALIDEUR);

            assertThrows(RessourceIntrouvableException.class,
                    () -> controle.deciderProfilCompte(requestId, MakerCheckerStatus.ACCEPTED, null));
            verifyNoInteractions(iam);
        }

        @Test
        @DisplayName("une demande illisible est refusée à la validation, pour être rejetée")
        void demandeIllisible() {
            enAttente(MakerCheckerEntityName.PROFIL_COMPTE, compteId, Map.of("codeProfil", "PROFIL_AUDIT"), AUTEUR);
            connecte(VALIDEUR);

            ConflitMetierException refus = assertThrows(ConflitMetierException.class,
                    () -> controle.deciderProfilCompte(requestId, MakerCheckerStatus.ACCEPTED, null));
            assertEquals("DEMANDE_ILLISIBLE", refus.getCode());
        }
    }

    @Nested
    @DisplayName("Profils d'un poste")
    class ProfilsDUnPoste {

        @Test
        @DisplayName("le rattachement se demande, puis s'applique à la validation")
        void rattachement() {
            controle.demanderRattachement(posteId, " PROFIL_AUDIT ");

            verify(iam).controlerRattachement(posteId, " PROFIL_AUDIT ");
            Map<String, Object> soumise = chargeSoumise(MakerCheckerEntityName.PROFIL_POSTE, posteId, MakerCheckerOperationType.CREATE);
            assertEquals(Map.of("operation", "RATTACHER", "codeProfil", "PROFIL_AUDIT"), soumise);
            verify(iam, never()).rattacherProfilAuPoste(any(), any());

            enAttente(MakerCheckerEntityName.PROFIL_POSTE, posteId, soumise, AUTEUR);
            connecte(VALIDEUR);
            controle.deciderProfilPoste(requestId, MakerCheckerStatus.ACCEPTED, null);
            verify(iam).rattacherProfilAuPoste(posteId, "PROFIL_AUDIT");
        }

        @Test
        @DisplayName("le détachement se demande, puis s'applique à la validation")
        void detachement() {
            when(iam.controlerDetachement(posteId, "profil_audit"))
                    .thenReturn(ProfilPosteEntity.builder().posteId(posteId).profil(audit).build());

            controle.demanderDetachement(posteId, "profil_audit");
            Map<String, Object> soumise = chargeSoumise(MakerCheckerEntityName.PROFIL_POSTE, posteId, MakerCheckerOperationType.DELETE);
            assertEquals(Map.of("operation", "DETACHER", "codeProfil", "PROFIL_AUDIT"), soumise);

            enAttente(MakerCheckerEntityName.PROFIL_POSTE, posteId, soumise, AUTEUR);
            connecte(VALIDEUR);
            controle.deciderProfilPoste(requestId, MakerCheckerStatus.ACCEPTED, null);
            verify(iam).detacherProfilDuPoste(posteId, "PROFIL_AUDIT");
        }
    }

    @Test
    @DisplayName("chaque route exige sa permission avant tout accès : soumettre, décider, lister")
    void permissions() {
        Map<String, Executable> cas = new LinkedHashMap<>();
        cas.put("attribution", () -> controle.demanderAttribution(compteId, "PROFIL_AUDIT", null, null, null, null));
        cas.put("retrait", () -> controle.demanderRetrait(compteId, UUID.randomUUID()));
        cas.put("rattachement", () -> controle.demanderRattachement(posteId, "PROFIL_AUDIT"));
        cas.put("détachement", () -> controle.demanderDetachement(posteId, "PROFIL_AUDIT"));
        cas.put("décision compte", () -> controle.deciderProfilCompte(requestId, MakerCheckerStatus.ACCEPTED, null));
        cas.put("décision poste", () -> controle.deciderProfilPoste(requestId, MakerCheckerStatus.ACCEPTED, null));
        cas.put("file des comptes", () -> controle.demandesAValider(MakerCheckerEntityName.PROFIL_COMPTE, null));
        cas.put("demandes d'un compte", () -> controle.demandesEnCours(MakerCheckerEntityName.PROFIL_COMPTE, compteId));
        Map<String, Permissions> attendues = Map.of(
                "attribution", Permissions.INIT_UPDATE_USER, "retrait", Permissions.INIT_UPDATE_USER,
                "rattachement", Permissions.INIT_UPDATE_USER, "détachement", Permissions.INIT_UPDATE_USER,
                "décision compte", Permissions.VALIDATE_OR_REJECT_USER, "décision poste", Permissions.VALIDATE_OR_REJECT_USER,
                "file des comptes", Permissions.VALIDATE_OR_REJECT_USER, "demandes d'un compte", Permissions.GET_FULL_USER_INFO);

        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(any());
        cas.forEach((nom, appel) -> {
            clearInvocations(utilsService);
            assertThrows(AccesRefuseException.class, appel, nom);
            verify(utilsService).hasPermission(attendues.get(nom));
        });
        verifyNoInteractions(iam);
        verify(workflowService, never()).submitChange(any(), anyString(), any(), any());
        verify(demandes, never()).findById(any());
    }

    @Test
    @DisplayName("la fiche d'un compte montre ses demandes en attente, avec le profil et l'auteur ; une demande expirée n'y figure plus")
    void demandesDuCompte() {
        UtilisateurEntity auditrice = UtilisateurEntity.builder().id(compteId).username("m.ewane").prenom("Marthe").nom("Ewane")
                .natureCompte(NatureCompte.HORS_EMPLOYE).build();
        UtilisateurEntity auteur = UtilisateurEntity.builder().id(UUID.fromString(AUTEUR)).prenom("Paul").nom("Mbarga").build();
        MakerCheckerRequestEntity attente = MakerCheckerRequestEntity.builder().id(requestId)
                .entityName(MakerCheckerEntityName.PROFIL_COMPTE).entityPk(compteId.toString()).makerId(AUTEUR)
                .status(MakerCheckerStatus.PENDING).payload(charge(OperationProfil.ATTRIBUER, "PROFIL_AUDIT", "dateFin", "2027-03-31"))
                .createdAt(MAINTENANT).expiredAt(MAINTENANT.plus(30, ChronoUnit.DAYS)).build();
        MakerCheckerRequestEntity expiree = MakerCheckerRequestEntity.builder().id(UUID.randomUUID())
                .entityName(MakerCheckerEntityName.PROFIL_COMPTE).entityPk(compteId.toString()).makerId(AUTEUR)
                .status(MakerCheckerStatus.PENDING).payload(Map.of()).expiredAt(MAINTENANT.minusSeconds(1)).build();
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                compteId.toString(), MakerCheckerEntityName.PROFIL_COMPTE, MakerCheckerStatus.PENDING))
                .thenReturn(List.of(attente, expiree));
        when(utilisateurs.findById(compteId)).thenReturn(Optional.of(auditrice));
        when(utilisateurs.findById(auteur.getId())).thenReturn(Optional.of(auteur));
        when(profils.findByCodeIgnoreCase("PROFIL_AUDIT")).thenReturn(Optional.of(audit));

        List<DemandeProfilOutput> liste = controle.demandesEnCours(MakerCheckerEntityName.PROFIL_COMPTE, compteId);

        assertEquals(1, liste.size());
        DemandeProfilOutput d = liste.get(0);
        assertEquals(OperationProfil.ATTRIBUER, d.operation());
        assertEquals("m.ewane", d.compteUsername());
        assertEquals("Marthe Ewane", d.compteNom());
        assertEquals("Audit externe", d.libelleProfil());
        assertEquals(LocalDate.of(2027, 3, 31), d.dateFin());
        assertEquals("Paul Mbarga", d.auteurNom());
    }
}
