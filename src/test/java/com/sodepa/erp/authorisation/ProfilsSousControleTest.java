package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilCompte;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilFonctionnel;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilPoste;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationRegleSod;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import com.sodepa.erp.authorisation.application.inputs.AttributionProfilInput;
import com.sodepa.erp.authorisation.application.inputs.RattachementProfilInput;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.application.OperationProfil;
import com.sodepa.erp.authorisation.application.ProfilsSousControle;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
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
import java.util.Set;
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
    private final RegleSodRepository regles = mock(RegleSodRepository.class);
    private final Clock horloge = Clock.fixed(MAINTENANT, ZoneId.of("Africa/Douala"));

    private final ProfilsSousControle controle = new ProfilsSousControle(iam,
            new CircuitReferentielBudgetaire(demandes, workflowService, utilsService, utilisateurs, horloge),
            demandes, utilisateurs, postes, profils, regles, utilsService, horloge,
            new ControleCreation(demandes, mock(WorkflowOperationEnAttenteRepository.class)),
            new RegleCreationProfilCompte(iam), new RegleCreationProfilPoste(iam, mock(ProfilPosteRepository.class)),
            new RegleCreationProfilFonctionnel(iam, profils), new RegleCreationRegleSod(iam, regles));

    private final UUID compteId = UUID.randomUUID();
    private final UUID posteId = UUID.randomUUID();
    private final UUID requestId = UUID.randomUUID();
    private final ProfilFonctionnelEntity audit = ProfilFonctionnelEntity.builder().id(UUID.randomUUID())
            .code("PROFIL_AUDIT").libelle("Audit externe").actif(true).build();

    @BeforeEach
    void preparer() {
        connecte(AUTEUR);
        when(workflowService.submitChange(any(), anyString(), any(), any())).thenReturn(requestId);
        when(workflowService.submitChange(any(), anyString(), any(), any(), any(), any())).thenReturn(requestId);
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(anyString(), any(), any())).thenReturn(List.of());
    }

    private void connecte(String utilisateurId) {
        when(utilsService.getCurrentUserData()).thenReturn(UserData.builder().userId(utilisateurId).username("u").build());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> chargeSoumise(MakerCheckerEntityName type, UUID objet, MakerCheckerOperationType operation) {
        // Une création contrôlée part avec sa clé de doublon (six arguments), le reste sans.
        List<Map<String, Object>> charges = mockingDetails(workflowService).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals("submitChange"))
                .filter(i -> i.getArgument(0) == type && objet.toString().equals(i.getArgument(1))
                        && i.getArgument(3) == operation)
                .map(i -> (Map<String, Object>) i.getArgument(2))
                .toList();
        assertEquals(1, charges.size(), "une seule demande soumise");
        return charges.get(0);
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
            verify(iam).controlerAttribution(eq(new AttributionProfilInput(compteId, "PROFIL_AUDIT", null, null, 2027,
                    LocalDate.of(2027, 3, 31))), any(Constats.class));
            assertEquals(Map.of("operation", "ATTRIBUER", "codeProfil", "PROFIL_AUDIT", "exerciceAutorise", 2027,
                            "dateFin", "2027-03-31"),
                    chargeSoumise(MakerCheckerEntityName.PROFIL_COMPTE, compteId, MakerCheckerOperationType.CREATE));
            verify(iam, never()).affecterProfilAUtilisateur(any(), any(), any(), any(), any(), any());
        }

        @Test
        @DisplayName("une attribution que les règles refusent ne part pas")
        void attributionRefuseeNePartPas() {
            doAnswer(inv -> inv.getArgument(1, Constats.class).refuser("utilisateurId", "PROFIL_SUR_COMPTE_EMPLOYE", "refus"))
                    .when(iam).controlerAttribution(any(AttributionProfilInput.class), any(Constats.class));

            CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                    () -> controle.demanderAttribution(compteId, "PROFIL_AUDIT", null, null, null, null));
            assertEquals("PROFIL_SUR_COMPTE_EMPLOYE", refus.getCode());
            assertEquals("utilisateurId", refus.getVerification().constats().get(0).champ());
            verify(workflowService, never()).submitChange(any(), anyString(), any(), any());
            verify(workflowService, never()).submitChange(any(), anyString(), any(), any(), any(), any());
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

            verify(iam).controlerRattachement(eq(new RattachementProfilInput(posteId, " PROFIL_AUDIT ")), any(Constats.class));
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
        cas.put("file des profils fonctionnels", () -> controle.profilsFonctionnelsAValider(null));
        cas.put("file des règles SoD", () -> controle.reglesSodAValider(null));
        Map<String, Permissions> attendues = Map.of(
                "attribution", Permissions.INIT_UPDATE_USER, "retrait", Permissions.INIT_UPDATE_USER,
                "rattachement", Permissions.INIT_UPDATE_USER, "détachement", Permissions.INIT_UPDATE_USER,
                "décision compte", Permissions.VALIDATE_OR_REJECT_USER, "décision poste", Permissions.VALIDATE_OR_REJECT_USER,
                "file des comptes", Permissions.VALIDATE_OR_REJECT_USER, "demandes d'un compte", Permissions.GET_FULL_USER_INFO,
                "file des profils fonctionnels", Permissions.VALIDATE_OR_REJECT_USER,
                "file des règles SoD", Permissions.VALIDATE_OR_REJECT_USER);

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

    /**
     * #221 : le valideur d'une définition de profil ou de règle SoD voit ce
     * qu'il approuve, et non plus le seul code de l'objet.
     */
    @Nested
    @DisplayName("Files du valideur (#221)")
    class FilesDuValideur {

        private final UUID profilId = UUID.randomUUID();

        private MakerCheckerRequestEntity demande(MakerCheckerEntityName type, MakerCheckerOperationType operation,
                                                  Map<String, Object> charge) {
            return MakerCheckerRequestEntity.builder().id(requestId).entityName(type).entityPk(profilId.toString())
                    .makerId(AUTEUR).status(MakerCheckerStatus.PENDING).checkerOperationType(operation)
                    .payload(new HashMap<>(charge)).createdAt(MAINTENANT).expiredAt(MAINTENANT.plus(30, ChronoUnit.DAYS))
                    .build();
        }

        private void enFile(MakerCheckerEntityName type, MakerCheckerRequestEntity... liste) {
            when(demandes.findAllByEntityNameAndStatusAndMakerIdNot(eq(type), eq(MakerCheckerStatus.PENDING), eq(VALIDEUR), any()))
                    .thenReturn(new PageImpl<>(List.of(liste), PageRequest.of(0, 20), liste.length));
        }

        @Test
        @DisplayName("modification d'un profil : fiche proposée, fiche en vigueur, écarts de permissions et porteurs touchés")
        void modificationDUnProfil() {
            connecte(VALIDEUR);
            ProfilFonctionnelEntity enVigueur = ProfilFonctionnelEntity.builder().id(profilId).code("PROFIL_AUDIT")
                    .libelle("Audit externe").plafondEngagementFcfa(new BigDecimal("1000000")).mfaRequis(false)
                    .permissions(new java.util.HashSet<>(Set.of(Permissions.GET_FULL_USER_INFO, Permissions.INIT_UPDATE_USER)))
                    .actif(true).build();
            when(profils.findByCodeIgnoreCase("PROFIL_AUDIT")).thenReturn(Optional.of(enVigueur));
            when(iam.porteursDuProfil(profilId)).thenReturn(new IamGouvernanceService.PorteursProfil(2, 3, 1));
            when(utilisateurs.findById(UUID.fromString(AUTEUR))).thenReturn(Optional.of(
                    UtilisateurEntity.builder().id(UUID.fromString(AUTEUR)).prenom("Paul").nom("Mbarga").build()));
            enFile(MakerCheckerEntityName.PROFIL_FONCTIONNEL, demande(MakerCheckerEntityName.PROFIL_FONCTIONNEL,
                    MakerCheckerOperationType.UPDATE, charge(OperationProfil.CREER_OU_MODIFIER_PROFIL, "PROFIL_AUDIT",
                            "libelle", "Audit externe renforcé", "plafondEngagementFcfa", "5000000", "mfaRequis", true,
                            "permissions", List.of("VALIDATE_OR_REJECT_USER", "GET_FULL_USER_INFO"))));

            List<DemandeProfilFonctionnelOutput> file = controle.profilsFonctionnelsAValider(PageRequest.of(0, 20)).content();

            assertEquals(1, file.size());
            DemandeProfilFonctionnelOutput d = file.get(0);
            assertEquals(MakerCheckerOperationType.UPDATE, d.checkerOperationType());
            assertEquals("Paul Mbarga", d.auteurNom());
            assertEquals(new FicheProfilFonctionnel("PROFIL_AUDIT", "Audit externe renforcé", null, new BigDecimal("5000000"),
                    true, List.of("GET_FULL_USER_INFO", "VALIDATE_OR_REJECT_USER")), d.proposition());
            assertEquals(new FicheProfilFonctionnel("PROFIL_AUDIT", "Audit externe", null, new BigDecimal("1000000"),
                    false, List.of("GET_FULL_USER_INFO", "INIT_UPDATE_USER")), d.actuel());
            assertEquals(List.of("VALIDATE_OR_REJECT_USER"), d.permissionsAjoutees());
            assertEquals(List.of("INIT_UPDATE_USER"), d.permissionsRetirees());
            assertEquals(List.of(2, 3, 1), List.of(d.porteursDirects(), d.titulairesPostes(), d.delegataires()));
        }

        @Test
        @DisplayName("création d'un profil : pas de fiche en vigueur, toutes les permissions sont gagnées, personne n'est touché")
        void creationDUnProfil() {
            connecte(VALIDEUR);
            when(profils.findByCodeIgnoreCase("PROFIL_NEUF")).thenReturn(Optional.empty());
            enFile(MakerCheckerEntityName.PROFIL_FONCTIONNEL, demande(MakerCheckerEntityName.PROFIL_FONCTIONNEL,
                    MakerCheckerOperationType.CREATE, charge(OperationProfil.CREER_OU_MODIFIER_PROFIL, "PROFIL_NEUF",
                            "libelle", "Neuf", "mfaRequis", false, "permissions", List.of("GET_FULL_USER_INFO"))));

            DemandeProfilFonctionnelOutput d = controle.profilsFonctionnelsAValider(PageRequest.of(0, 20)).content().get(0);

            assertNull(d.actuel());
            assertEquals(List.of("GET_FULL_USER_INFO"), d.permissionsAjoutees());
            assertEquals(List.of(), d.permissionsRetirees());
            assertEquals(List.of(0, 0, 0), List.of(d.porteursDirects(), d.titulairesPostes(), d.delegataires()));
            verify(iam, never()).porteursDuProfil(any());
        }

        @Test
        @DisplayName("une permission inconnue reste affichée, et une charge illisible laisse la demande listée sans proposition")
        void chargesDifficiles() {
            connecte(VALIDEUR);
            when(profils.findByCodeIgnoreCase(anyString())).thenReturn(Optional.empty());
            MakerCheckerRequestEntity ancienne = demande(MakerCheckerEntityName.PROFIL_FONCTIONNEL, MakerCheckerOperationType.CREATE,
                    charge(OperationProfil.CREER_OU_MODIFIER_PROFIL, "PROFIL_A", "permissions", List.of("PERMISSION_RETIREE")));
            MakerCheckerRequestEntity illisible = demande(MakerCheckerEntityName.PROFIL_FONCTIONNEL, MakerCheckerOperationType.CREATE,
                    charge(OperationProfil.CREER_OU_MODIFIER_PROFIL, "PROFIL_B", "plafondEngagementFcfa", "beaucoup"));
            enFile(MakerCheckerEntityName.PROFIL_FONCTIONNEL, ancienne, illisible);

            List<DemandeProfilFonctionnelOutput> file = controle.profilsFonctionnelsAValider(PageRequest.of(0, 20)).content();

            assertEquals(List.of("PERMISSION_RETIREE"), file.get(0).proposition().permissions());
            assertNull(file.get(1).proposition());
            assertEquals("PROFIL_B", file.get(1).codeProfil());
        }

        @Test
        @DisplayName("règle SoD : la proposition est montrée telle qu'elle sera enregistrée, face à la règle en vigueur")
        void regleSod() {
            connecte(VALIDEUR);
            RegleSodEntity enVigueur = RegleSodEntity.builder().codeRegle("SOD-TEST-001").libelle("Saisie et validation")
                    .typeIncompatibilite("PERMISSION_VS_PERMISSION").elementA("INIT_UPDATE_USER")
                    .elementB("VALIDATE_OR_REJECT_USER").bloquant(true).regleGestionRef("RG-REF-021").risqueMetier("Fraude")
                    .build();
            when(regles.findByCodeRegleIgnoreCase("SOD-TEST-001")).thenReturn(Optional.of(enVigueur));
            enFile(MakerCheckerEntityName.REGLE_SOD, demande(MakerCheckerEntityName.REGLE_SOD, MakerCheckerOperationType.UPDATE,
                    charge(OperationProfil.CREER_OU_MODIFIER_REGLE_SOD, "SOD-TEST-001", "libelle", "Saisie et validation",
                            "elementA", "INIT_UPDATE_USER", "elementB", "GET_FULL_USER_INFO", "regleGestionRef", "RG-REF-021",
                            "risqueMetier", "Fraude", "bloquant", true)));

            DemandeRegleSodOutput d = controle.reglesSodAValider(PageRequest.of(0, 20)).content().get(0);

            assertEquals(new FicheRegleSod("SOD-TEST-001", "Saisie et validation", "PERMISSION_VS_PERMISSION",
                    "INIT_UPDATE_USER", "GET_FULL_USER_INFO", true, false, "RG-REF-021", "Fraude"), d.proposition());
            assertEquals(FicheRegleSod.depuis(enVigueur), d.actuel());
            assertEquals("SOD-TEST-001", d.codeRegle());
        }

        @Test
        @DisplayName("la décision applique exactement la fiche montrée au valideur")
        void decisionAppliqueLaFiche() {
            enAttente(MakerCheckerEntityName.PROFIL_FONCTIONNEL, profilId, charge(OperationProfil.CREER_OU_MODIFIER_PROFIL,
                    "PROFIL_AUDIT", "libelle", "Audit", "mfaRequis", true, "permissions", List.of("GET_FULL_USER_INFO")), AUTEUR);
            connecte(VALIDEUR);

            controle.deciderProfilFonctionnel(requestId, MakerCheckerStatus.ACCEPTED, null);

            ArgumentCaptor<ProfilFonctionnelEntity> applique = ArgumentCaptor.forClass(ProfilFonctionnelEntity.class);
            verify(iam).creerOuMettreAJourProfil(applique.capture());
            assertEquals(new FicheProfilFonctionnel("PROFIL_AUDIT", "Audit", null, null, true, List.of("GET_FULL_USER_INFO")),
                    FicheProfilFonctionnel.depuis(applique.getValue()));
        }
    }

    @Nested
    @DisplayName("message d'une seconde demande sur le même objet")
    class MessageDemandeEnAttente {

        @BeforeEach
        void uneDemandeAttendDeja() {
            when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(anyString(), any(), any()))
                    .thenReturn(List.of(MakerCheckerRequestEntity.builder().expiredAt(MAINTENANT.plusSeconds(60)).build()));
        }

        private String message(org.junit.jupiter.api.function.Executable demande) {
            ConflitMetierException refus = assertThrows(ConflitMetierException.class, demande);
            assertEquals("DEMANDE_EN_ATTENTE", refus.getCode());
            return refus.getMessage();
        }

        @Test
        @DisplayName("sur un profil : « Une demande sur le profil X »")
        void profil() {
            assertEquals("Une demande sur le profil PROFIL_AUDIT attend déjà sa validation : faites-la trancher d'abord.",
                    message(() -> {
                        when(profils.findByCodeIgnoreCase("PROFIL_AUDIT")).thenReturn(Optional.of(audit));
                        controle.demanderProfilFonctionnel(
                                new DemandeProfilFonctionnelRequest("profil_audit", "Audit", null, null, false, Set.of(), null));
                    }));
        }

        @Test
        @DisplayName("sur une règle SoD : « Une demande sur la règle SoD X »")
        void regleSod() {
            assertEquals("Une demande sur la règle SoD SOD-X attend déjà sa validation : faites-la trancher d'abord.",
                    message(() -> {
                        when(regles.findByCodeRegleIgnoreCase("SOD-X")).thenReturn(Optional.of(RegleSodEntity.builder()
                                .id(UUID.randomUUID()).codeRegle("SOD-X").build()));
                        controle.demanderRegleSod(new DemandeRegleSodRequest("sod-x", "Règle",
                                "PERMISSION_VS_PERMISSION", "INIT_CREATE_TIERS", "VALIDATE_OR_REJECT_TIERS", null, null, true, null));
                    }));
        }

        @Test
        @DisplayName("sur un compte et sur un poste : « les profils de ce compte », « de ce poste »")
        void compteEtPoste() {
            assertEquals("Une demande sur les profils de ce compte attend déjà sa validation : faites-la trancher d'abord.",
                    message(() -> controle.demanderAttribution(compteId, "PROFIL_AUDIT", null, null, null, null)));
            assertEquals("Une demande sur les profils de ce poste attend déjà sa validation : faites-la trancher d'abord.",
                    message(() -> controle.demanderRattachement(posteId, "PROFIL_AUDIT")));
        }
    }
}
