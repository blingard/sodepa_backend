package com.sodepa.erp.workflow.application.operations;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.DemandeSoumiseException;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.DecisionDuMoteur;
import com.sodepa.erp.workflow.application.WorkflowService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Une opération sous circuit part en validation, puis s'exécute telle que demandée. */
class CatalogueOperationsTest {

    record Pesee(UUID animal, double poids, LocalDate date) {
    }

    /** Service d'exemple : ce qu'il reçoit, une fois exécuté. */
    public static class Pesees {
        final List<Object[]> recues = new ArrayList<>();

        @SousCircuit(operation = "TEST_PESEE", libelle = "Pesée d'un animal",
                permission = Permissions.CREATE_BOVIN, decision = Permissions.VALIDATE_BOVIN, objet = 0)
        public void peser(UUID animal, Pesee pesee) {
            recues.add(new Object[]{animal, pesee});
        }
    }

    private final ApplicationContext contexte = mock(ApplicationContext.class);
    private final MakerCheckerRequestJpaRepo demandes = mock(MakerCheckerRequestJpaRepo.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final Pesees service = new Pesees();
    private CatalogueOperations catalogue;
    private CircuitDesOperations aspect;

    @org.junit.jupiter.api.AfterEach
    void finDeRequete() {
        org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
    }

    @BeforeEach
    void preparer() {
        // Les opérations ne partent en validation que depuis un écran : une requête est en cours.
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(
                        new org.springframework.mock.web.MockHttpServletRequest()));
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        catalogue = new CatalogueOperations(contexte, json, demandes, tx);
        ReflectionTestUtils.setField(catalogue, "workflowService", workflow);
        when(contexte.getBeanDefinitionNames()).thenReturn(new String[]{"pesees"});
        doReturn(Pesees.class).when(contexte).getType("pesees");
        when(contexte.getBean("pesees")).thenReturn(service);
        catalogue.inscrire();
        aspect = new CircuitDesOperations(catalogue, utils);
    }

    private SousCircuit regle() throws NoSuchMethodException {
        return Pesees.class.getMethod("peser", UUID.class, Pesee.class).getAnnotation(SousCircuit.class);
    }

    private ProceedingJoinPoint appel(Object... args) {
        ProceedingJoinPoint appel = mock(ProceedingJoinPoint.class);
        when(appel.getArgs()).thenReturn(args);
        return appel;
    }

    @Test
    @DisplayName("hors du moteur, l'opération n'écrit rien : elle part dans son circuit et répond « soumise »")
    @SuppressWarnings("unchecked")
    void soumission() throws Throwable {
        UUID animal = UUID.randomUUID();
        UUID demande = UUID.randomUUID();
        when(workflow.submitChange(any(), anyString(), anyMap(), any(), anyString())).thenReturn(demande);
        ProceedingJoinPoint appel = appel(animal, new Pesee(animal, 412.5, LocalDate.of(2026, 12, 1)));

        DemandeSoumiseException reponse = assertThrows(DemandeSoumiseException.class, () -> aspect.soumettre(appel, regle()));

        assertEquals(demande.toString(), reponse.getDetails().get("demandeId"));
        verify(appel, never()).proceed();
        verify(utils).hasAnyPermission(Permissions.CREATE_BOVIN);
        var charge = org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(workflow).submitChange(eq(MakerCheckerEntityName.OPERATION), eq("TEST_PESEE:" + animal), charge.capture(),
                eq(MakerCheckerOperationType.UPDATE), eq("WF-TEST_PESEE"));
        assertEquals("TEST_PESEE", charge.getValue().get("operation"));
        assertEquals(Permissions.VALIDATE_BOVIN, catalogue.decisionPour(charge.getValue()).orElseThrow());
    }

    @Test
    @DisplayName("sans le droit de la méthode, rien ne part en validation")
    void sansDroit() {
        doThrow(new com.sodepa.erp.share.erreurs.AccesRefuseException("non")).when(utils).hasAnyPermission(any());
        assertThrows(com.sodepa.erp.share.erreurs.AccesRefuseException.class,
                () -> aspect.soumettre(appel(UUID.randomUUID(), null), regle()));
        verifyNoInteractions(workflow);
    }

    @Test
    @DisplayName("une seconde demande sur le même objet est refusée tant que la première attend")
    void doublon() {
        UUID animal = UUID.randomUUID();
        MakerCheckerRequestEntity enAttente = new MakerCheckerRequestEntity();
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc("TEST_PESEE:" + animal,
                MakerCheckerEntityName.OPERATION, MakerCheckerStatus.PENDING)).thenReturn(List.of(enAttente));
        assertEquals("DEMANDE_DEJA_EN_ATTENTE", assertThrows(ConflitMetierException.class,
                () -> aspect.soumettre(appel(animal, null), regle())).getCode());
    }

    @Test
    @DisplayName("dans le moteur, l'opération s'exécute")
    void dansLeMoteur() throws Throwable {
        ProceedingJoinPoint appel = appel();
        DecisionDuMoteur.pendant(() -> {
            try {
                aspect.soumettre(appel, regle());
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        });
        verify(appel).proceed();
    }

    @Test
    @DisplayName("approuvée, l'opération s'exécute avec les arguments demandés, relus dans leurs types")
    void execution() {
        UUID animal = UUID.randomUUID();
        Pesee pesee = new Pesee(animal, 412.5, LocalDate.of(2026, 12, 1));
        MakerCheckerRequestEntity demande = new MakerCheckerRequestEntity();
        demande.setPayload(Map.of("operation", "TEST_PESEE",
                "arguments", List.of(json.convertValue(animal, Object.class), json.convertValue(pesee, Object.class))));

        catalogue.executer(demande);

        assertEquals(1, service.recues.size());
        assertEquals(animal, service.recues.get(0)[0]);
        assertEquals(pesee, service.recues.get(0)[1]);
    }

    /** Service d'un module qui ignore le moteur : sa règle est déclarée ailleurs. */
    public static class Archives {
        public void archiver(UUID document, String motif) {
        }
    }

    private void inscrireAvec(OperationsDeclarees.Declaration declaration) {
        when(contexte.getBeanDefinitionNames()).thenReturn(new String[]{"pesees", "archives"});
        doReturn(Archives.class).when(contexte).getType("archives");
        OperationsDeclarees declarees = () -> List.of(declaration);
        when(contexte.getBeansOfType(OperationsDeclarees.class)).thenReturn(Map.of("declarees", declarees));
        catalogue = new CatalogueOperations(contexte, json, demandes, mock(PlatformTransactionManager.class));
        catalogue.inscrire();
    }

    @Test
    @DisplayName("une opération déclarée hors de sa classe est sous circuit comme une opération annotée")
    void declaree() throws Exception {
        inscrireAvec(new OperationsDeclarees.Declaration(Archives.class, "archiver",
                RegleOperation.surObjet("TEST_ARCHIVAGE", "Archivage", Permissions.ARCHIVE_DOCUMENT_GED, 0)));

        var regle = catalogue.regleDe(Archives.class.getMethod("archiver", UUID.class, String.class)).orElseThrow();
        assertEquals("TEST_ARCHIVAGE", regle.operation());
        assertTrue(catalogue.operation("TEST_ARCHIVAGE").isPresent());
        assertTrue(catalogue.operation("TEST_PESEE").isPresent());
        assertTrue(catalogue.regleDe(Pesees.class.getMethod("toString")).isEmpty());
    }

    @Test
    @DisplayName("une déclaration qui ne trouve pas sa méthode empêche le démarrage")
    void declarationOrpheline() {
        assertThrows(IllegalStateException.class, () -> inscrireAvec(new OperationsDeclarees.Declaration(Archives.class,
                "supprimer", RegleOperation.de("TEST_SUPPRESSION", "Suppression", Permissions.DELETE_DOCUMENT_GED))));
    }

    @Test
    @DisplayName("une opération inconnue ou modifiée depuis la demande ne s'exécute pas")
    void inexecutable() {
        MakerCheckerRequestEntity demande = new MakerCheckerRequestEntity();
        demande.setPayload(Map.of("operation", "INCONNUE", "arguments", List.of()));
        assertEquals("OPERATION_INCONNUE", assertThrows(ConflitMetierException.class, () -> catalogue.executer(demande)).getCode());
        demande.setPayload(Map.of("operation", "TEST_PESEE", "arguments", List.of("un seul")));
        assertEquals("OPERATION_MODIFIEE", assertThrows(ConflitMetierException.class, () -> catalogue.executer(demande)).getCode());
        assertTrue(service.recues.isEmpty());
    }

    record Fiche(String nom, String motifDoublon) {
    }

    /** Service qui crée une fiche : sa création passe par le contrôle unique du type FICHE. */
    public static class Fiches {
        @SousCircuit(operation = "TEST_FICHE", libelle = "Création d'une fiche", permission = Permissions.CREATE_BOVIN,
                decision = Permissions.VALIDATE_BOVIN, creation = "FICHE")
        public void creer(Fiche fiche) {
        }
    }

    private SousCircuit regleFiche() throws NoSuchMethodException {
        return Fiches.class.getMethod("creer", Fiche.class).getAnnotation(SousCircuit.class);
    }

    @Test
    @DisplayName("une création sous circuit passe par son contrôle : la demande garde la clé et le motif, pas les arguments")
    @SuppressWarnings("unchecked")
    void creationControlee() throws Throwable {
        var creations = mock(com.sodepa.erp.workflow.application.creation.CreationsSousCircuit.class);
        ReflectionTestUtils.setField(catalogue, "creations", creations);
        Fiche fiche = new Fiche("Dupont", "homonyme connu");
        var doublon = new com.sodepa.erp.share.doublons.SignalementDoublon("dupont", "homonyme connu", List.of());
        when(creations.exiger("FICHE", fiche)).thenReturn(doublon);
        when(workflow.submitChange(any(), anyString(), anyMap(), any(), anyString(), any())).thenReturn(UUID.randomUUID());

        assertThrows(DemandeSoumiseException.class, () -> aspect.soumettre(appel(fiche), regleFiche()));

        var charge = org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(workflow).submitChange(eq(MakerCheckerEntityName.OPERATION), startsWith("TEST_FICHE:"), charge.capture(),
                eq(MakerCheckerOperationType.UPDATE), eq("WF-TEST_FICHE"), eq(doublon));
        assertEquals("FICHE", charge.getValue().get("creation"));
        Map<String, Object> formulaire = (Map<String, Object>) ((List<Object>) charge.getValue().get("arguments")).get(0);
        assertEquals("Dupont", formulaire.get("nom"));
        assertFalse(formulaire.containsKey("motifDoublon"));
    }

    @Test
    @DisplayName("refusée par son contrôle, une création ne part pas en validation")
    void creationRefusee() {
        var creations = mock(com.sodepa.erp.workflow.application.creation.CreationsSousCircuit.class);
        ReflectionTestUtils.setField(catalogue, "creations", creations);
        Fiche fiche = new Fiche("Dupont", null);
        var refus = new com.sodepa.erp.share.doublons.CreationContesteeException(new com.sodepa.erp.share.doublons.VerificationCreation(
                List.of(com.sodepa.erp.share.doublons.Constat.refus("nom", "CHAMP_OBLIGATOIRE", "obligatoire"))));
        when(creations.exiger("FICHE", fiche)).thenThrow(refus);

        assertThrows(com.sodepa.erp.share.doublons.CreationContesteeException.class,
                () -> aspect.soumettre(appel(fiche), regleFiche()));
        verifyNoInteractions(workflow);
    }

    @Test
    @DisplayName("dans le moteur, la création est contrôlée une dernière fois avant de s'exécuter")
    void creationDansLeMoteur() throws Throwable {
        var creations = mock(com.sodepa.erp.workflow.application.creation.CreationsSousCircuit.class);
        ReflectionTestUtils.setField(catalogue, "creations", creations);
        Fiche fiche = new Fiche("Dupont", null);
        ProceedingJoinPoint appel = appel(fiche);
        DecisionDuMoteur.pendant(() -> {
            try {
                aspect.soumettre(appel, regleFiche());
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        });
        var ordre = inOrder(creations, appel);
        ordre.verify(creations).exigerALaCreation("FICHE", fiche);
        ordre.verify(appel).proceed();
    }
}
