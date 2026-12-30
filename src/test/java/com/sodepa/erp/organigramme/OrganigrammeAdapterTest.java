package com.sodepa.erp.organigramme;

import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationAffectation;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationDelegation;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationPoste;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationUnite;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;

import com.sodepa.erp.organigramme.application.exceptions.BudgetedHeadcountExceededException;
import com.sodepa.erp.organigramme.application.exceptions.ConflictAffectationException;
import com.sodepa.erp.organigramme.application.exceptions.CyclicDependencyException;
import com.sodepa.erp.organigramme.application.exceptions.OrganigrammeNotFoundException;
import com.sodepa.erp.organigramme.application.inputs.*;
import com.sodepa.erp.organigramme.application.outputs.*;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.entities.*;
import com.sodepa.erp.organigramme.infrastructure.repo.*;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrganigrammeAdapterTest {

    @Mock
    private UniteOrganisationnelleRepository uniteRepository;

    @Mock
    private PosteRepository posteRepository;

    @Mock
    private AffectationPosteRepository affectationRepository;

    @Mock
    private OrganigrammeVersionRepository versionRepository;

    @Mock
    private DelegationPouvoirRepository delegationRepository;

    @Mock
    private UserRepository userRepository;

        @Mock
    private TypeStructureRepository typeStructureRepository;

    @Mock
    private ObjectifUniteRepository objectifRepository;

    @Mock
    private EmployeRepository employeRepository;

    @Mock
    private com.sodepa.erp.workflow.application.WorkflowService workflowService;

    @Mock
    private com.sodepa.erp.share.UtilsService utilsService;

    @org.mockito.Spy
    private com.fasterxml.jackson.databind.ObjectMapper objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();

    @Mock
    private com.sodepa.erp.audit.application.usecase.AuditEventPublisher auditEventPublisher;

    @Mock
    private MakerCheckerRequestJpaRepo demandes;

    @Mock
    private WorkflowOperationEnAttenteRepository saisies;

    private OrganigrammeAdapter adapter;

    private UniteOrganisationnelleEntity directionGenerale;
    private UniteOrganisationnelleEntity ranchJakiri;
    private PosteEntity posteDG;
    private PosteEntity posteChefRanch;
    private UtilisateurEntity userDG;
    private UtilisateurEntity userChefRanch;
    private EmployeEntity empDG;
    private EmployeEntity empChefRanch;

    @BeforeEach
    void setUp() {
        adapter = new OrganigrammeAdapter(uniteRepository, posteRepository, affectationRepository, versionRepository,
                delegationRepository, userRepository, typeStructureRepository, objectifRepository, employeRepository,
                workflowService, utilsService, objectMapper, auditEventPublisher, new ControleCreation(demandes, saisies),
                new GenerateurDeCodes(null), new RegleCreationUnite(() -> adapter, uniteRepository),
                new RegleCreationPoste(() -> adapter, posteRepository),
                new RegleCreationAffectation(() -> adapter, affectationRepository),
                new RegleCreationDelegation(() -> adapter, delegationRepository));
        directionGenerale = UniteOrganisationnelleEntity.builder()
                .id(UUID.randomUUID())
                .code("DG")
                .intitule("Direction Générale SODEPA")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION_GENERALE)
                .materializedPath("/DG/")
                .localisation("Yaoundé")
                .statut(StatutUnite.ACTIF)
                .dateCreation(LocalDate.of(2025, 1, 1))
                .build();

        ranchJakiri = UniteOrganisationnelleEntity.builder()
                .id(UUID.randomUUID())
                .code("RNCH-JAK")
                .intitule("Ranch de Jakiri")
                .typeUnite(TypeUniteOrganisationnelle.RANCH)
                .parent(directionGenerale)
                .materializedPath("/DG/RNCH-JAK/")
                .localisation("Jakiri, Nord-Ouest")
                .statut(StatutUnite.ACTIF)
                .dateCreation(LocalDate.of(2025, 1, 1))
                .build();

        posteDG = PosteEntity.builder()
                .id(UUID.randomUUID())
                .codePoste("PST-DG")
                .intitule("Directeur Général")
                .uniteOrganisationnelle(directionGenerale)
                .posteSuperieur(null)
                .effectifAutorise(1)
                .effectifActuel(1)
                .categorieConvention(CategorieConvention.CADRE_DIRIGEANT)
                .statut(StatutPoste.OUVERT)
                .build();

        posteChefRanch = PosteEntity.builder()
                .id(UUID.randomUUID())
                .codePoste("PST-CHEF-RNCH-JAK")
                .intitule("Chef de Ranch de Jakiri")
                .uniteOrganisationnelle(ranchJakiri)
                .posteSuperieur(posteDG)
                .effectifAutorise(1)
                .effectifActuel(1)
                .categorieConvention(CategorieConvention.CADRE_SUPERIEUR)
                .statut(StatutPoste.OUVERT)
                .build();

        userDG = UtilisateurEntity.builder()
                .natureCompte(NatureCompte.EMPLOYE)
                .id(UUID.randomUUID())
                .username("dg.sodepa")
                .nom("Directeur")
                .prenom("Général")
                .email("dg@sodepa.cm")
                .actif(true)
                .build();

        userChefRanch = UtilisateurEntity.builder()
                .natureCompte(NatureCompte.EMPLOYE)
                .id(UUID.randomUUID())
                .username("chef.jakiri")
                .nom("Tchinda")
                .prenom("Paul")
                .email("tchinda@sodepa.cm")
                .actif(true)
                .build();

        empDG = EmployeEntity.builder().id(UUID.randomUUID()).matricule("SOD-0001").utilisateur(userDG)
                .statutActivite(StatutActivite.EN_FONCTION).build();
        empChefRanch = EmployeEntity.builder().id(UUID.randomUUID()).matricule("SOD-0002").utilisateur(userChefRanch)
                .statutActivite(StatutActivite.EN_FONCTION).build();
    }

    @Test
    @DisplayName("Création d'une unité racine : soumise sans code, le code et le chemin sont attribués à la création")
    void testCreerUniteRacine() {
        CreerUniteInput input = CreerUniteInput.builder()
                .intitule("Direction Générale SODEPA")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION_GENERALE)
                .parentId(null)
                .localisation("Yaoundé")
                .build();

        UniteOrganisationnelleOutput output = adapter.creerUnite(input);

        assertNotNull(output);
        assertNull(output.code());
        verify(workflowService).submitChange(eq(com.sodepa.erp.utils.MakerCheckerEntityName.UNITE_ORGANISATIONNELLE), anyString(),
                argThat(charge -> !charge.containsKey("code")), eq(com.sodepa.erp.utils.MakerCheckerOperationType.CREATE), isNull(), any());
    }

    @Test
    @DisplayName("Création d'une unité enfant : le parent est vérifié, la demande part sans code")
    void testCreerUniteEnfant() {
        when(uniteRepository.findById(directionGenerale.getId())).thenReturn(Optional.of(directionGenerale));

        CreerUniteInput input = CreerUniteInput.builder()
                .intitule("Ranch de Faro")
                .typeUnite(TypeUniteOrganisationnelle.RANCH)
                .parentId(directionGenerale.getId())
                .localisation("Faro")
                .build();

        UniteOrganisationnelleOutput output = adapter.creerUnite(input);

        assertNotNull(output);
        assertNull(output.code());
        verify(workflowService).submitChange(eq(com.sodepa.erp.utils.MakerCheckerEntityName.UNITE_ORGANISATIONNELLE), anyString(),
                anyMap(), eq(com.sodepa.erp.utils.MakerCheckerOperationType.CREATE), isNull(), any());
    }

    @Test
    @DisplayName("Détection de cycle lors du déplacement d'une unité")
    void testDeplacerUniteCycleRejete() {
        // Tenter de déplacer Direction Générale (/DG/) comme enfant du Ranch de Jakiri (/DG/RNCH-JAK/)
        when(uniteRepository.findById(directionGenerale.getId())).thenReturn(Optional.of(directionGenerale));
        when(uniteRepository.findById(ranchJakiri.getId())).thenReturn(Optional.of(ranchJakiri));

        DeplacerUniteInput input = DeplacerUniteInput.builder()
                .uniteId(directionGenerale.getId())
                .nouveauParentId(ranchJakiri.getId())
                .build();

        assertThrows(CyclicDependencyException.class, () -> adapter.deplacerUnite(input));
    }

    @Test
    @DisplayName("Rejet du dépassement de l'effectif budgété autorisé")
    void testDepassementEffectifAutoriseRejete() {
        when(employeRepository.findById(empChefRanch.getId())).thenReturn(Optional.of(empChefRanch));
        when(posteRepository.findById(posteChefRanch.getId())).thenReturn(Optional.of(posteChefRanch));
        when(affectationRepository.findFirstByEmployeIdAndTypeAffectationAndStatut(
                empChefRanch.getId(), TypeAffectation.TITULAIRE, StatutAffectation.ACTIF))
                .thenReturn(Optional.empty());

        // Effectif autorisé = 1, et il y a déjà 1 actif
        when(affectationRepository.countByPosteIdAndStatut(posteChefRanch.getId(), StatutAffectation.ACTIF))
                .thenReturn(1L);

        AffecterCollaborateurInput input = AffecterCollaborateurInput.builder()
                .employeId(empChefRanch.getId())
                .posteId(posteChefRanch.getId())
                .typeAffectation(TypeAffectation.TITULAIRE)
                .dateDebut(LocalDate.now())
                .build();

        CreationContesteeException refus = assertThrows(CreationContesteeException.class, () -> adapter.affecterCollaborateur(input));
        assertEquals("EFFECTIF_BUDGETE_ATTEINT", refus.getCode());
        assertEquals("posteId", refus.getVerification().constats().get(0).champ());
    }

    @Test
    @DisplayName("Rejet de double affectation titulaire active")
    void testDoubleAffectationTitulaireRejetee() {
        when(employeRepository.findById(empChefRanch.getId())).thenReturn(Optional.of(empChefRanch));
        when(posteRepository.findById(posteChefRanch.getId())).thenReturn(Optional.of(posteChefRanch));

        AffectationPosteEntity existante = AffectationPosteEntity.builder()
                .id(UUID.randomUUID())
                .employe(empChefRanch)
                .poste(posteDG)
                .typeAffectation(TypeAffectation.TITULAIRE)
                .statut(StatutAffectation.ACTIF)
                .build();

        when(affectationRepository.findFirstByEmployeIdAndTypeAffectationAndStatut(
                empChefRanch.getId(), TypeAffectation.TITULAIRE, StatutAffectation.ACTIF))
                .thenReturn(Optional.of(existante));

        AffecterCollaborateurInput input = AffecterCollaborateurInput.builder()
                .employeId(empChefRanch.getId())
                .posteId(posteChefRanch.getId())
                .typeAffectation(TypeAffectation.TITULAIRE)
                .dateDebut(LocalDate.now())
                .build();

        assertEquals("AFFECTATION_TITULAIRE_EXISTANTE",
                assertThrows(CreationContesteeException.class, () -> adapter.affecterCollaborateur(input)).getCode());
    }

    @Test
    @DisplayName("RG-HAB-004 : l'affectation désigne un employé, sans lui la demande n'est pas soumise")
    void affectationSansEmployeRefusee() {
        AffecterCollaborateurInput input = AffecterCollaborateurInput.builder()
                .posteId(posteChefRanch.getId())
                .typeAffectation(TypeAffectation.TITULAIRE)
                .dateDebut(LocalDate.now())
                .build();

        ApiException refus = assertThrows(ApiException.class, () -> adapter.affecterCollaborateur(input));
        assertEquals("EMPLOYE_REQUIS", refus.getCode());
        verifyNoInteractions(workflowService);
    }

    @Test
    @DisplayName("RG-HAB-006 : un identifiant qui n'est pas celui d'un employé (un compte hors employé, par exemple) est introuvable")
    void affectationRefuseeHorsDossierEmploye() {
        UUID compteHorsEmploye = UUID.randomUUID();
        when(employeRepository.findById(compteHorsEmploye)).thenReturn(Optional.empty());

        AffecterCollaborateurInput input = AffecterCollaborateurInput.builder()
                .employeId(compteHorsEmploye)
                .posteId(posteChefRanch.getId())
                .typeAffectation(TypeAffectation.TITULAIRE)
                .dateDebut(LocalDate.now())
                .build();

        assertEquals("EMPLOYE_INTROUVABLE",
                assertThrows(CreationContesteeException.class, () -> adapter.affecterCollaborateur(input)).getCode());
        verifyNoInteractions(workflowService);
    }

    @Test
    @DisplayName("RG-HAB-009 : un employé sorti des effectifs n'est plus affecté")
    void affectationRefuseeAUnEmployeSorti() {
        empChefRanch.setStatutActivite(StatutActivite.DEMISSION);
        when(employeRepository.findById(empChefRanch.getId())).thenReturn(Optional.of(empChefRanch));

        AffecterCollaborateurInput input = AffecterCollaborateurInput.builder()
                .employeId(empChefRanch.getId())
                .posteId(posteChefRanch.getId())
                .typeAffectation(TypeAffectation.TITULAIRE)
                .dateDebut(LocalDate.now())
                .build();

        ApiException refus = assertThrows(ApiException.class, () -> adapter.affecterCollaborateur(input));
        assertEquals("EMPLOYE_SORTI", refus.getCode());
        verifyNoInteractions(workflowService);
    }

    @Test
    @DisplayName("RG-HAB-008 : une délégation vers un compte hors employé est refusée, la demande n'est pas soumise")
    void delegationRefuseeVersUnCompteHorsEmploye() {
        UtilisateurEntity auditrice = UtilisateurEntity.builder().id(UUID.randomUUID()).username("m.ewane")
                .natureCompte(NatureCompte.HORS_EMPLOYE).actif(true).build();
        when(userRepository.findById(userDG.getId())).thenReturn(Optional.of(userDG));
        when(userRepository.findById(auditrice.getId())).thenReturn(Optional.of(auditrice));

        CreerDelegationInput input = CreerDelegationInput.builder()
                .delegantId(userDG.getId())
                .delegataireId(auditrice.getId())
                .typeDelegation(TypeDelegation.TOTALE)
                .dateDebut(Instant.now())
                .dateFin(Instant.now().plus(10, ChronoUnit.DAYS))
                .build();

        ApiException refus = assertThrows(ApiException.class, () -> adapter.creerDelegation(input));
        assertEquals("DELEGATION_HORS_EMPLOYE", refus.getCode());
        verifyNoInteractions(workflowService);
    }

    // ─── #227 : seule la délégation totale est appliquée ────────────────────

    private CreerDelegationInput delegation(TypeDelegation type, BigDecimal plafond) {
        return CreerDelegationInput.builder()
                .delegantId(userDG.getId())
                .delegataireId(userChefRanch.getId())
                .typeDelegation(type)
                .plafondMontant(plafond)
                .dateDebut(Instant.now())
                .dateFin(Instant.now().plus(10, ChronoUnit.DAYS))
                .build();
    }

    @Test
    @DisplayName("#227 : une délégation limitée à un type est refusée (400), rien n'est soumis")
    void delegationLimiteeRefusee() {
        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> adapter.creerDelegation(delegation(TypeDelegation.RH_CONGES, null)));

        assertEquals("TYPE_DELEGATION_NON_APPLIQUE", refus.getCode());
        String message = refus.getVerification().constats().get(0).message();
        assertTrue(message.contains("tous les droits"), message);
        verifyNoInteractions(workflowService);
    }

    @Test
    @DisplayName("#227 : une délégation totale plafonnée est refusée (400), le plafond n'étant pas appliqué")
    void delegationPlafonneeRefusee() {
        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> adapter.creerDelegation(delegation(TypeDelegation.TOTALE, BigDecimal.valueOf(5_000_000))));

        assertEquals("PLAFOND_DELEGATION_NON_APPLIQUE", refus.getCode());
        verifyNoInteractions(workflowService);
    }

    private com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput
            demandeEnAttente(String type, com.sodepa.erp.utils.MakerCheckerStatus decision) {
        UUID demande = UUID.randomUUID();
        UUID valideur = UUID.randomUUID();
        Map<String, Object> charge = new HashMap<>();
        charge.put("delegantId", userDG.getId().toString());
        charge.put("delegataireId", userChefRanch.getId().toString());
        charge.put("typeDelegation", type);
        when(workflowService.findById(demande, com.sodepa.erp.utils.MakerCheckerEntityName.DELEGATION_SIGNATURE))
                .thenReturn(new com.sodepa.erp.share.MakerCheckerOutput(demande,
                        com.sodepa.erp.utils.MakerCheckerEntityName.DELEGATION_SIGNATURE, UUID.randomUUID().toString(),
                        null, null, com.sodepa.erp.utils.MakerCheckerStatus.PENDING, charge, null, Instant.now(), null,
                        Instant.now().plus(1, ChronoUnit.DAYS), com.sodepa.erp.utils.MakerCheckerOperationType.CREATE, null));
        when(utilsService.getCurrentUserData()).thenReturn(new com.sodepa.erp.share.UserData("checker", "Checker",
                valideur.toString(), Set.of(), null, Set.of(), "s", "j", UUID.randomUUID().toString(), Set.of()));
        return new com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput(
                demande, decision, "Essai", com.sodepa.erp.utils.MakerCheckerOperationType.CREATE);
    }

    @Test
    @DisplayName("#227 : une demande limitée soumise avant la règle n'est pas acceptée (409), rien n'est créé")
    void demandeLimiteeEnAttenteNonAcceptee() {
        var decision = demandeEnAttente("ACHATS", com.sodepa.erp.utils.MakerCheckerStatus.ACCEPTED);

        com.sodepa.erp.share.erreurs.ConflitMetierException refus = assertThrows(
                com.sodepa.erp.share.erreurs.ConflitMetierException.class,
                () -> adapter.validateOrRejectDelegation(decision));

        assertEquals("TYPE_DELEGATION_NON_APPLIQUE", refus.getCode());
        verify(delegationRepository, never()).save(any());
        verify(workflowService, never()).update(any(), any(), any(), any());
    }

    @Test
    @DisplayName("#227 : la même demande se rejette normalement")
    void demandeLimiteeEnAttenteRejetee() {
        var decision = demandeEnAttente("ACHATS", com.sodepa.erp.utils.MakerCheckerStatus.REJECTED);

        adapter.validateOrRejectDelegation(decision);

        verify(workflowService).update(decision.id(), com.sodepa.erp.utils.MakerCheckerStatus.REJECTED, "Essai",
                utilsService.getCurrentUserData().userId());
        verify(delegationRepository, never()).save(any());
    }

    @Test
    @DisplayName("#227 : une délégation limitée existante est signalée, ni supprimée ni modifiée")
    void delegationLimiteeExistanteSignalee() {
        DelegationPouvoirEntity limitee = DelegationPouvoirEntity.builder().id(UUID.randomUUID())
                .delegant(userDG).delegataire(userChefRanch).typeDelegation(TypeDelegation.RH_CONGES)
                .dateDebut(Instant.now()).dateFin(Instant.now().plus(5, ChronoUnit.DAYS))
                .statut(StatutDelegation.ACTIVE).build();
        DelegationPouvoirEntity plafonnee = DelegationPouvoirEntity.builder().id(UUID.randomUUID())
                .delegant(userDG).delegataire(userChefRanch).typeDelegation(TypeDelegation.TOTALE)
                .plafondMontant(BigDecimal.valueOf(5_000_000))
                .dateDebut(Instant.now()).dateFin(Instant.now().plus(5, ChronoUnit.DAYS))
                .statut(StatutDelegation.ACTIVE).build();
        DelegationPouvoirEntity totale = DelegationPouvoirEntity.builder().id(UUID.randomUUID())
                .delegant(userDG).delegataire(userChefRanch).typeDelegation(TypeDelegation.TOTALE)
                .dateDebut(Instant.now()).dateFin(Instant.now().plus(5, ChronoUnit.DAYS))
                .statut(StatutDelegation.ACTIVE).build();
        when(delegationRepository.findAll()).thenReturn(List.of(limitee, plafonnee, totale));

        List<DelegationOutput> sorties = adapter.listerDelegationsActives();

        assertEquals(List.of(true, true, false), sorties.stream().map(DelegationOutput::limiteNonAppliquee).toList());
        assertEquals(TypeDelegation.RH_CONGES, sorties.get(0).typeDelegation());
        verify(delegationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Résolution managériale N+1 directe")
    void testResolutionManagerDirect() {
        AffectationPosteEntity affChefRanch = AffectationPosteEntity.builder()
                .id(UUID.randomUUID())
                .employe(empChefRanch)
                .poste(posteChefRanch)
                .typeAffectation(TypeAffectation.TITULAIRE)
                .statut(StatutAffectation.ACTIF)
                .build();

        AffectationPosteEntity affDG = AffectationPosteEntity.builder()
                .id(UUID.randomUUID())
                .employe(empDG)
                .poste(posteDG)
                .typeAffectation(TypeAffectation.TITULAIRE)
                .statut(StatutAffectation.ACTIF)
                .build();

        when(affectationRepository.findByEmployeUtilisateurIdAndStatut(userChefRanch.getId(), StatutAffectation.ACTIF))
                .thenReturn(List.of(affChefRanch));

        when(affectationRepository.findByPosteIdAndStatut(posteDG.getId(), StatutAffectation.ACTIF))
                .thenReturn(List.of(affDG));

        Optional<UtilisateurEntity> manager = adapter.getManagerDirect(userChefRanch.getId());

        assertTrue(manager.isPresent());
        assertEquals(userDG.getId(), manager.get().getId());
        assertEquals("Directeur", manager.get().getNom());
    }

    @Test
    @DisplayName("Routage vers le délégataire en cas de délégation active du manager")
    void testRoutageDelegationActuelle() {
        UtilisateurEntity delegataire = UtilisateurEntity.builder()
                .natureCompte(NatureCompte.EMPLOYE)
                .id(UUID.randomUUID())
                .username("adjoint.dg")
                .nom("Adjoint")
                .prenom("DG")
                .email("adjoint@sodepa.cm")
                .actif(true)
                .build();

        AffectationPosteEntity affChefRanch = AffectationPosteEntity.builder()
                .id(UUID.randomUUID())
                .employe(empChefRanch)
                .poste(posteChefRanch)
                .typeAffectation(TypeAffectation.TITULAIRE)
                .statut(StatutAffectation.ACTIF)
                .build();

        AffectationPosteEntity affDG = AffectationPosteEntity.builder()
                .id(UUID.randomUUID())
                .employe(empDG)
                .poste(posteDG)
                .typeAffectation(TypeAffectation.TITULAIRE)
                .statut(StatutAffectation.ACTIF)
                .build();

        when(affectationRepository.findByEmployeUtilisateurIdAndStatut(userChefRanch.getId(), StatutAffectation.ACTIF))
                .thenReturn(List.of(affChefRanch));

        when(affectationRepository.findByPosteIdAndStatut(posteDG.getId(), StatutAffectation.ACTIF))
                .thenReturn(List.of(affDG));

        DelegationPouvoirEntity delegation = DelegationPouvoirEntity.builder()
                .id(UUID.randomUUID())
                .delegant(userDG)
                .delegataire(delegataire)
                .typeDelegation(TypeDelegation.TOTALE)
                .plafondMontant(BigDecimal.valueOf(10_000_000))
                .dateDebut(Instant.now().minus(1, ChronoUnit.DAYS))
                .dateFin(Instant.now().plus(5, ChronoUnit.DAYS))
                .statut(StatutDelegation.ACTIVE)
                .build();

        when(delegationRepository.findActiveDelegations(eq(userDG.getId()), any(Instant.class), eq(TypeDelegation.BUDGETAIRE_SEULE)))
                .thenReturn(List.of(delegation));

        Optional<UtilisateurEntity> approbateur = adapter.resoudreApprobateurActuel(
                userChefRanch.getId(), BigDecimal.valueOf(5_000_000), TypeDelegation.BUDGETAIRE_SEULE);

        assertTrue(approbateur.isPresent());
        assertEquals(delegataire.getId(), approbateur.get().getId());
        assertEquals("Adjoint", approbateur.get().getNom());
    }

    @Test
    @DisplayName("Contrôle d'accès basé sur la structure (ABAC) : visibilité selon le chemin matérialisé")
    void testControleAccesUniteABAC() {
        AffectationPosteEntity affChefRanch = AffectationPosteEntity.builder()
                .id(UUID.randomUUID())
                .employe(empChefRanch)
                .poste(posteChefRanch)
                .typeAffectation(TypeAffectation.TITULAIRE)
                .statut(StatutAffectation.ACTIF)
                .build();

        when(affectationRepository.findByEmployeUtilisateurIdAndStatut(userChefRanch.getId(), StatutAffectation.ACTIF))
                .thenReturn(List.of(affChefRanch));

        when(uniteRepository.findById(ranchJakiri.getId())).thenReturn(Optional.of(ranchJakiri));
        when(uniteRepository.findById(directionGenerale.getId())).thenReturn(Optional.of(directionGenerale));

        // Le chef de ranch (/DG/RNCH-JAK/) a accès à sa propre unité
        assertTrue(adapter.hasAccessToUnite(userChefRanch.getId(), ranchJakiri.getId()));

        // Le chef de ranch n'a pas accès à la Direction Générale (/DG/)
        assertFalse(adapter.hasAccessToUnite(userChefRanch.getId(), directionGenerale.getId()));
    }
}
