package com.sodepa.erp.workflow.application.creation;

import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilCompte;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilFonctionnel;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilPoste;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationRegleSod;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationAffectation;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationDelegation;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationPoste;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationUnite;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationDerogation;
import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationEmploye;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.user.infrastructure.adapter.regles.RegleCreationUser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.infrastructure.adapter.circuit.MarcheDossierCreateurCircuit;
import com.sodepa.erp.achats.infrastructure.adapter.circuit.MarcheDossierCreateurCircuit.CreationMarcheDossierCircuit;
import com.sodepa.erp.achats.infrastructure.entities.FournisseurEntity;
import com.sodepa.erp.achats.infrastructure.entities.MarcheDossierEntity;
import com.sodepa.erp.achats.infrastructure.entities.TypeProcedureAchat;
import com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.authentication.application.ports.MotDePasseInitial;
import com.sodepa.erp.authentication.infrastructure.adapter.MotsDePasseProvisoires;
import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.adapter.circuit.ProfilCompteCreateurCircuit;
import com.sodepa.erp.authorisation.infrastructure.adapter.circuit.ProfilCompteCreateurCircuit.CreationProfilCompteCircuit;
import com.sodepa.erp.authorisation.infrastructure.adapter.circuit.ProfilFonctionnelCreateurCircuit;
import com.sodepa.erp.authorisation.infrastructure.adapter.circuit.ProfilFonctionnelCreateurCircuit.CreationProfilFonctionnelCircuit;
import com.sodepa.erp.authorisation.infrastructure.adapter.circuit.ProfilPosteCreateurCircuit;
import com.sodepa.erp.authorisation.infrastructure.adapter.circuit.ProfilPosteCreateurCircuit.CreationProfilPosteCircuit;
import com.sodepa.erp.authorisation.infrastructure.adapter.circuit.RegleSodCreateurCircuit;
import com.sodepa.erp.authorisation.infrastructure.adapter.circuit.RegleSodCreateurCircuit.CreationRegleSodCircuit;
import com.sodepa.erp.authorisation.infrastructure.adapter.circuit.RegleSodCreateurCircuit.TypeIncompatibiliteSod;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.circuit.ExerciceBudgetaireCreateurCircuit;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.circuit.ExerciceBudgetaireCreateurCircuit.CreationExerciceBudgetaireCircuit;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import com.sodepa.erp.comptabilite.generale.application.usecase.EcritureValidatedEvent;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.EcritureAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit.EcritureCreateurCircuit;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit.EcritureCreateurCircuit.CreationEcritureCircuit;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.EcritureEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.JournalEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.PeriodeComptableEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.EcritureRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.JournalRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.PeriodeComptableRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.TiersRepository;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.messagerie.application.AdressesMessagerie;
import com.sodepa.erp.messagerie.application.BoitesMessagerie;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.AffectationPosteCreateurCircuit;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.AffectationPosteCreateurCircuit.CreationAffectationPosteCircuit;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.DerogationPermissionCreateurCircuit;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.DerogationPermissionCreateurCircuit.CreationDerogationPermissionCircuit;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.UniteOrganisationnelleCreateurCircuit;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.UniteOrganisationnelleCreateurCircuit.CreationUniteCircuit;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DerogationPermissionEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.rh.infrastructure.adapter.circuit.EmployeCreateurCircuit;
import com.sodepa.erp.rh.infrastructure.adapter.circuit.EmployeCreateurCircuit.CreationEmployeCircuit;
import com.sodepa.erp.rh.infrastructure.entities.ContratTravailEntity;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.GrilleSalarialeEntity;
import com.sodepa.erp.rh.infrastructure.entities.Sexe;
import com.sodepa.erp.rh.infrastructure.entities.SituationMatrimoniale;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.infrastructure.entities.StatutContrat;
import com.sodepa.erp.rh.infrastructure.entities.TypeContrat;
import com.sodepa.erp.rh.infrastructure.repo.ContratTravailRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.rh.infrastructure.repo.GrilleSalarialeRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.tresorerie.regies.application.RegiesTresorerieService;
import com.sodepa.erp.tresorerie.regies.infrastructure.adapter.circuit.RegieDepenseCreateurCircuit;
import com.sodepa.erp.tresorerie.regies.infrastructure.adapter.circuit.RegieDepenseCreateurCircuit.CreationDepenseRegieCircuit;
import com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieDepenseEntity;
import com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieEntity;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieDepenseRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.user.infrastructure.adapter.UserAdapter;
import com.sodepa.erp.user.infrastructure.adapter.circuit.UserCreateurCircuit;
import com.sodepa.erp.user.infrastructure.adapter.circuit.UserCreateurCircuit.CreationUserCircuit;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.CodeJournal;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.StatutEcriture;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.application.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.repository.CrudRepository;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Une entité née d'un circuit est celle que le module aurait créée : mêmes
 * refus, mêmes effets (Keycloak, boîte professionnelle, contrat, caisse). Les
 * services sont réels, seuls les dépôts et les systèmes externes sont simulés.
 *
 * <p>La création s'exécute sous la session du dernier valideur, qui n'a pas
 * forcément le droit de demander : aucun droit n'y est donc contrôlé.</p>
 */
class CreateursModulesTest {

    private static final ZoneId DOUALA = ZoneId.of("Africa/Douala");
    private static final LocalDate AUJOURD_HUI = LocalDate.now(DOUALA);

    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private final Clock horloge = Clock.fixed(Instant.now(), DOUALA);
    private final UUID makerId = UUID.randomUUID();
    private final UUID checkerId = UUID.randomUUID();
    private final ContexteCreation contexte = new ContexteCreation(UUID.randomUUID(), makerId, checkerId, Map.of());

    private final UtilsService utils = mock(UtilsService.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final UserRepository comptes = depot(UserRepository.class);
    private final EmployeRepository employes = depot(EmployeRepository.class);
    private final PosteRepository postes = depot(PosteRepository.class);
    private final UniteOrganisationnelleRepository unites = depot(UniteOrganisationnelleRepository.class);
    private final AffectationPosteRepository affectations = depot(AffectationPosteRepository.class);
    private final KeycloakProvisioningPort keycloak = mock(KeycloakProvisioningPort.class);
    private final MotsDePasseProvisoires motsDePasse = mock(MotsDePasseProvisoires.class);
    private final MotDePasseInitial provisoire = MotDePasseInitial.provisoire("Propre#Au#Compte7");
    /** Les paramètres valent leur valeur par défaut. */
    private final ParametreConfigurationService parametres = mock(ParametreConfigurationService.class,
            inv -> inv.getArguments().length == 2 && inv.getMethod().getReturnType().isInstance(inv.getArgument(1))
                    ? inv.getArgument(1) : RETURNS_DEFAULTS.answer(inv));

    private RhService rh;

    @BeforeEach
    void preparer() {
        when(motsDePasse.nouveau()).thenReturn(provisoire);
        when(keycloak.createKeycloakUser(any(), any(), any(), any(), any(), anyBoolean(), any())).thenReturn(UUID.randomUUID());
        // Le dernier valideur n'a aucun droit de création : un contrôle de droit ferait échouer le circuit.
        doThrow(new IllegalStateException("droit contrôlé à tort")).when(utils).hasPermission(any(Permissions.class));
        when(utils.getCurrentUserIdOrNull()).thenReturn(checkerId);
    }

    // ─── Comptes ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("USER : compte hors employé créé dans Keycloak, avec un mot de passe provisoire envoyé à son titulaire")
    void compteHorsEmploye() {
        UserAdapter[] adaptateur = new UserAdapter[1];
        RegleCreationUser regle = new RegleCreationUser(() -> adaptateur[0], comptes);
        adaptateur[0] = service(UserAdapter.class, comptes, workflow, json, utils, keycloak, horloge, motsDePasse,
                controle, regle);
        UserCreateurCircuit createur = new UserCreateurCircuit(adaptateur[0], regle);

        controle.exigerSansDoublon(createur.regle(), compte(AUJOURD_HUI.plusMonths(3)));
        String id = createur.creer(compte(AUJOURD_HUI.plusMonths(3)), contexte);

        UtilisateurEntity cree = enregistre(comptes, UtilisateurEntity.class);
        assertEquals(id, cree.getId().toString());
        assertEquals(NatureCompte.HORS_EMPLOYE, cree.getNatureCompte());
        assertEquals(AUJOURD_HUI.plusMonths(3), cree.getFinAcces());
        verify(keycloak).createKeycloakUser(eq(cree.getId()), any(), any(), any(), any(), anyBoolean(), eq(provisoire));
        assertEquals("marie.ewane", cree.getUsername(), "identifiant attribué à la création : prénom.nom");
        verify(motsDePasse).envoyer(eq("m.ewane@cabinet-x.cm"), any(), eq("marie.ewane"), eq("Propre#Au#Compte7"));
        verifyNoInteractions(workflow);

        refuse("FIN_ACCES_PASSEE", () -> controle.exigerSansDoublon(createur.regle(), compte(AUJOURD_HUI.minusDays(1))));
        // Un compte de même e-mail : doublon certain, qui bloque jusqu'à la création réelle.
        when(comptes.memeEmail("m.ewane@cabinet-x.cm")).thenReturn(List.<Object[]>of(new Object[]{cree.getId().toString(), "marie.ewane"}));
        refuse("DOUBLON_CERTAIN", () -> createur.creer(compte(AUJOURD_HUI.plusMonths(3)), contexte));
    }

    private final ControleCreation controle = new ControleCreation(null, null);

    private static CreationUserCircuit compte(LocalDate finAcces) {
        return new CreationUserCircuit("Ewane", "Marie", "m.ewane@cabinet-x.cm", "+237690000000", finAcces);
    }

    @Test
    @DisplayName("EMPLOYE : compte Keycloak, boîte professionnelle, matricule SDP- et contrat signé")
    void recrutement() {
        ContratTravailRepository contrats = depot(ContratTravailRepository.class);
        BoitesMessagerie boites = mock(BoitesMessagerie.class);
        EmployeCreateurCircuit createur = recrutements(contrats, boites);
        UniteOrganisationnelleEntity unite = unite("DRH", "/DRH/");
        doAnswer(inv -> {
            ContratTravailEntity contrat = identifier(inv);
            when(contrats.findFirstByEmployeIdOrderByDateCreationDesc(contrat.getEmploye().getId())).thenReturn(Optional.of(contrat));
            return contrat;
        }).when(contrats).save(any());

        controle.exigerSansDoublon(createur.regle(), employe(unite.getId()));
        String id = createur.creer(employe(unite.getId()), contexte);

        UtilisateurEntity compte = enregistre(comptes, UtilisateurEntity.class);
        assertEquals(NatureCompte.EMPLOYE, compte.getNatureCompte());
        verify(keycloak).createKeycloakUser(eq(compte.getId()), any(), eq("paul.mbarga@sodepa.cm"), any(), any(), anyBoolean(), eq(provisoire));
        verify(boites).preparerBoitePersonnelle(compte);

        EmployeEntity employe = enregistre(employes, EmployeEntity.class);
        assertEquals(id, employe.getId().toString());
        assertSame(compte, employe.getUtilisateur());
        assertTrue(employe.getMatricule().matches("SDP-\\d{4}-\\d{4,}"), employe.getMatricule());
        assertEquals(StatutActivite.EN_FONCTION, employe.getStatutActivite());
        ContratTravailEntity contrat = enregistre(contrats, ContratTravailEntity.class);
        assertEquals(StatutContrat.APPROUVE_DG, contrat.getStatut());
        assertEquals(contexte.instanceId(), contrat.getWorkflowInstanceId());
        verify(workflow, never()).submitChange(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("EMPLOYE : une unité encore à naître ne bloque pas la saisie ; un e-mail déjà pris, si")
    void controleDuRecrutement() {
        EmployeCreateurCircuit createur = recrutements(depot(ContratTravailRepository.class), mock(BoitesMessagerie.class));

        assertDoesNotThrow(() -> controle.exigerSansDoublon(createur.regle(), employe(UUID.randomUUID())));
        refuse("UNITE_INTROUVABLE", () -> createur.creer(employe(UUID.randomUUID()), contexte));

        when(comptes.findByEmail("paul.mbarga@sodepa.cm")).thenReturn(Optional.of(UtilisateurEntity.builder().id(UUID.randomUUID()).build()));
        refuse("EMAIL_DEJA_UTILISE", () -> controle.exigerSansDoublon(createur.regle(), employe(UUID.randomUUID())));
        verify(employes, never()).save(any());
    }

    private EmployeCreateurCircuit recrutements(ContratTravailRepository contrats, BoitesMessagerie boites) {
        GrilleSalarialeRepository grilles = depot(GrilleSalarialeRepository.class);
        GrilleSalarialeEntity grille = GrilleSalarialeEntity.builder().id(UUID.randomUUID()).categorie(8).echelon("A")
                .salaireBase(new BigDecimal("250000")).build();
        when(grilles.findByCategorieAndEchelon(8, "A")).thenReturn(Optional.of(grille));
        RegleCreationEmploye regle = new RegleCreationEmploye(() -> rh, employes);
        rh = service(RhService.class, employes, grilles, unites, comptes, contrats, workflow, json, utils, controle, regle,
                new RegleCreationDerogation(() -> rh, depot(com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository.class)));
        AdressesMessagerie adresses = mock(AdressesMessagerie.class);
        when(adresses.professionnelle(any())).thenAnswer(inv -> inv.getArgument(0, String.class).endsWith("@sodepa.cm"));
        when(adresses.exigerAdresseValable(any())).thenAnswer(inv -> inv.getArgument(0));
        ReflectionTestUtils.setField(rh, "keycloakProvisioningPort", keycloak);
        ReflectionTestUtils.setField(rh, "motsDePasseProvisoires", motsDePasse);
        ReflectionTestUtils.setField(rh, "adressesMessagerie", adresses);
        ReflectionTestUtils.setField(rh, "boitesMessagerie", boites);
        return new EmployeCreateurCircuit(rh, unites, regle);
    }

    private static CreationEmployeCircuit employe(UUID uniteId) {
        return new CreationEmployeCircuit("Mbarga", "Paul", Sexe.values()[0], LocalDate.of(1990, 5, 4), "Yaoundé",
                SituationMatrimoniale.CELIBATAIRE, null, "paul.mbarga@sodepa.cm", "+237690000001", null, null, null, null,
                TypeContrat.CDI, AUJOURD_HUI, null, null, uniteId, 8, "A");
    }

    // ─── Habilitations ──────────────────────────────────────────────────────

    private final ProfilFonctionnelRepository profils = depot(ProfilFonctionnelRepository.class);
    private final AffectationProfilUtilisateurRepository attributions = depot(AffectationProfilUtilisateurRepository.class);
    private final RegleSodRepository regles = depot(RegleSodRepository.class);
    private final ProfilPosteRepository profilsDesPostes = depot(ProfilPosteRepository.class);
    private final UserManagementEnginePort moteur = mock(UserManagementEnginePort.class);

    private IamGouvernanceService iam() {
        IamGouvernanceService iam = service(IamGouvernanceService.class, profils, attributions, regles, comptes,
                profilsDesPostes, postes, affectations);
        ReflectionTestUtils.setField(iam, "userManagementEnginePort", moteur);
        ReflectionTestUtils.setField(iam, "utilsService", utils);
        return iam;
    }

    private void profil(String code, Permissions permission) {
        when(profils.findByCodeIgnoreCase(code)).thenReturn(Optional.of(ProfilFonctionnelEntity.builder()
                .id(UUID.randomUUID()).code(code).libelle(code).permissions(new HashSet<>(Set.of(permission))).actif(true).build()));
    }

    private UtilisateurEntity horsEmploye(UUID id, String username) {
        UtilisateurEntity compte = UtilisateurEntity.builder().id(id).username(username)
                .natureCompte(NatureCompte.HORS_EMPLOYE).finAcces(AUJOURD_HUI.plusMonths(6)).actif(true).build();
        connu(comptes, id, compte);
        return compte;
    }

    @Test
    @DisplayName("PROFIL_COMPTE : ni la personne qui saisit ni celle qui valide ne se visent ; un cumul interdit est refusé")
    void attributionDeProfil() {
        profil("SAISIE", Permissions.INIT_CREATE_ECRITURE);
        IamGouvernanceService iam = iam();
        ProfilCompteCreateurCircuit createur = new ProfilCompteCreateurCircuit(iam, comptes, profils,
                new RegleCreationProfilCompte(iam));
        horsEmploye(makerId, "maker");
        horsEmploye(checkerId, "checker");
        UUID beneficiaire = horsEmploye(UUID.randomUUID(), "m.ewane").getId();

        refuse("AUTO_ATTRIBUTION_INTERDITE", () -> createur.creer(attribution(makerId), contexte));
        refuse("AUTO_ATTRIBUTION_INTERDITE", () -> createur.creer(attribution(checkerId), contexte));

        when(moteur.resolveEffectivePermissions(any())).thenReturn(Set.of(Permissions.VALIDATE_OR_REJECT_ECRITURE));
        when(regles.findByActifTrueOrderByCodeRegleAsc()).thenReturn(List.of(RegleSodEntity.builder().id(UUID.randomUUID())
                .codeRegle("SOD-1").libelle("Saisie / validation").typeIncompatibilite("PERMISSION_VS_PERMISSION")
                .elementA("INIT_CREATE_ECRITURE").elementB("VALIDATE_OR_REJECT_ECRITURE").bloquant(true).actif(true).build()));
        refuse("CONFLIT_SOD", () -> controle.exigerSansDoublon(createur.regle(), attribution(beneficiaire)));
        refuse("CONFLIT_SOD", () -> createur.creer(attribution(beneficiaire), contexte));
        verify(attributions, never()).save(any());

        when(moteur.resolveEffectivePermissions(any())).thenReturn(Set.of());
        createur.creer(attribution(beneficiaire), contexte);
        AffectationProfilUtilisateurEntity creee = enregistre(attributions, AffectationProfilUtilisateurEntity.class);
        assertEquals(AUJOURD_HUI.plusMonths(6), creee.getDateFin(), "le profil s'arrête avec l'accès du compte");
        verify(moteur).evictAuthCache(beneficiaire);

        // Un compte qui naîtra dans le même circuit ne bloque pas la saisie.
        assertDoesNotThrow(() -> controle.exigerSansDoublon(createur.regle(), attribution(UUID.randomUUID())));
    }

    private static CreationProfilCompteCircuit attribution(UUID compteId) {
        return new CreationProfilCompteCircuit(compteId, "SAISIE", null, null, null, null);
    }

    @Test
    @DisplayName("PROFIL_POSTE : la personne qui a saisi le rattachement n'occupe pas le poste")
    void rattachementASonProprePoste() {
        profil("SAISIE", Permissions.INIT_CREATE_ECRITURE);
        PosteEntity poste = poste(2);
        UtilisateurEntity maker = UtilisateurEntity.builder().id(makerId).username("maker").build();
        when(affectations.findByPosteIdAndStatut(poste.getId(), StatutAffectation.ACTIF)).thenReturn(List.of(
                AffectationPosteEntity.builder().id(UUID.randomUUID()).poste(poste)
                        .employe(EmployeEntity.builder().id(UUID.randomUUID()).utilisateur(maker).build()).build()));
        IamGouvernanceService iam = iam();
        ProfilPosteCreateurCircuit createur = new ProfilPosteCreateurCircuit(iam, postes, profils,
                new RegleCreationProfilPoste(iam, profilsDesPostes));

        refuse("AUTO_ATTRIBUTION_INTERDITE",
                () -> createur.creer(new CreationProfilPosteCircuit(poste.getId(), "SAISIE"), contexte));
        verify(profilsDesPostes, never()).save(any());
    }

    @Test
    @DisplayName("PROFIL_FONCTIONNEL et REGLE_SOD : le code n'est pas saisi, il est attribué à la création")
    void codesAttribues() {
        IamGouvernanceService iam = iam();

        ProfilFonctionnelCreateurCircuit createurProfil = new ProfilFonctionnelCreateurCircuit(iam,
                new RegleCreationProfilFonctionnel(iam, profils));
        createurProfil.creer(new CreationProfilFonctionnelCircuit("Saisie", null, null, null), contexte);
        String codeProfil = enregistre(profils, ProfilFonctionnelEntity.class).getCode();
        assertTrue(codeProfil.matches("PF-\\d{4}-\\d{4,}"), codeProfil);

        RegleSodCreateurCircuit createurRegle = new RegleSodCreateurCircuit(iam, new RegleCreationRegleSod(iam, regles));
        CreationRegleSodCircuit regle = new CreationRegleSodCircuit("Règle",
                TypeIncompatibiliteSod.PERMISSION_VS_PERMISSION, "INIT_CREATE_ECRITURE", "VALIDATE_OR_REJECT_ECRITURE", "RG-1", null, true);
        refuse("ELEMENTS_REGLE_SOD_IDENTIQUES", () -> controle.exigerSansDoublon(createurRegle.regle(),
                new CreationRegleSodCircuit("Règle", TypeIncompatibiliteSod.PERMISSION_VS_PERMISSION,
                        "INIT_CREATE_ECRITURE", "init_create_ecriture", "RG-1", null, true)));
        createurRegle.creer(regle, contexte);
        String codeRegle = enregistre(regles, RegleSodEntity.class).getCodeRegle();
        assertTrue(codeRegle.matches("RS-\\d{4}-\\d{4,}"), codeRegle);
    }

    @Test
    @DisplayName("DEROGATION_PERMISSION : refusée aux comptes racines, accordée au nom de la personne qui l'a saisie")
    void derogation() {
        DerogationPermissionRepository derogations = depot(DerogationPermissionRepository.class);
        RegleCreationDerogation regle = new RegleCreationDerogation(() -> rh, derogations);
        rh = service(RhService.class, comptes, derogations, workflow, json, utils, controle, regle);
        DerogationPermissionCreateurCircuit createur = new DerogationPermissionCreateurCircuit(rh, comptes, regle);
        UtilisateurEntity maker = horsEmploye(makerId, "maker");
        UUID racine = horsEmploye(UUID.randomUUID(), "admin_maker").getId();
        UUID beneficiaire = horsEmploye(UUID.randomUUID(), "m.ewane").getId();

        refuse("DEROGATION_COMPTE_RACINE", () -> controle.exigerSansDoublon(createur.regle(), derogation(racine)));
        refuse("DEROGATION_COMPTE_RACINE", () -> createur.creer(derogation(racine), contexte));
        verify(derogations, never()).save(any());

        createur.creer(derogation(beneficiaire), contexte);
        assertSame(maker, enregistre(derogations, DerogationPermissionEntity.class).getAccordePar());
    }

    private static CreationDerogationPermissionCircuit derogation(UUID compteId) {
        return new CreationDerogationPermissionCircuit(compteId, Permissions.VIEW_ECRITURE, AUJOURD_HUI,
                AUJOURD_HUI.plusDays(10), "Intérim", null);
    }

    // ─── Organigramme ───────────────────────────────────────────────────────

    private OrganigrammeAdapter organigramme;
    private final RegleCreationUnite regleUnite = new RegleCreationUnite(() -> organigramme, unites);
    private final RegleCreationPoste reglePoste = new RegleCreationPoste(() -> organigramme, postes);
    private final RegleCreationAffectation regleAffectation = new RegleCreationAffectation(() -> organigramme, affectations);

    private OrganigrammeAdapter organigramme() {
        organigramme = service(OrganigrammeAdapter.class, unites, postes, affectations, comptes, employes, workflow, utils,
                json, controle, new GenerateurDeCodes(null), regleUnite, reglePoste, regleAffectation,
                new RegleCreationDelegation(() -> organigramme, depot(DelegationPouvoirRepository.class)));
        return organigramme;
    }

    @Test
    @DisplayName("AFFECTATION_POSTE : effectif budgété atteint, refus codé ; sinon l'effectif du poste avance")
    void affectation() {
        PosteEntity poste = poste(1);
        UUID employeId = UUID.randomUUID();
        connu(employes, employeId, EmployeEntity.builder().id(employeId).matricule("SDP-1")
                .statutActivite(StatutActivite.EN_FONCTION).build());
        AffectationPosteCreateurCircuit createur = new AffectationPosteCreateurCircuit(organigramme(), regleAffectation,
                employes, postes);
        CreationAffectationPosteCircuit saisie = new CreationAffectationPosteCircuit(employeId, poste.getId(),
                TypeAffectation.TITULAIRE, AUJOURD_HUI, null, null);

        when(affectations.countByPosteIdAndStatut(poste.getId(), StatutAffectation.ACTIF)).thenReturn(1L);
        refuse("EFFECTIF_BUDGETE_ATTEINT", () -> controle.exigerSansDoublon(createur.regle(), saisie));
        refuse("EFFECTIF_BUDGETE_ATTEINT", () -> createur.creer(saisie, contexte));
        verify(affectations, never()).save(any());

        when(affectations.countByPosteIdAndStatut(poste.getId(), StatutAffectation.ACTIF)).thenReturn(0L, 1L);
        createur.creer(saisie, contexte);
        assertSame(poste, enregistre(affectations, AffectationPosteEntity.class).getPoste());
        assertEquals(1, poste.getEffectifActuel());
    }

    @Test
    @DisplayName("UNITE_ORGANISATIONNELLE : code attribué à la création, chemin dans l'arbre calculé par le module")
    void unite() {
        UniteOrganisationnelleEntity parent = unite("DG", "/DG/");
        new UniteOrganisationnelleCreateurCircuit(organigramme(), regleUnite, unites).creer(
                new CreationUniteCircuit("Sous-direction RH", TypeUniteOrganisationnelle.values()[0], parent.getId(), null), contexte);

        UniteOrganisationnelleEntity creee = enregistre(unites, UniteOrganisationnelleEntity.class);
        assertTrue(creee.getCode().matches("UO-\\d{4}-\\d{4,}"), creee.getCode());
        assertEquals("/DG/" + creee.getCode() + "/", creee.getMaterializedPath());
    }

    private UniteOrganisationnelleEntity unite(String code, String chemin) {
        UniteOrganisationnelleEntity unite = UniteOrganisationnelleEntity.builder().id(UUID.randomUUID()).code(code)
                .intitule(code).materializedPath(chemin).build();
        connu(unites, unite.getId(), unite);
        return unite;
    }

    private PosteEntity poste(int effectifAutorise) {
        PosteEntity poste = PosteEntity.builder().id(UUID.randomUUID()).codePoste("PST-1").intitule("Poste")
                .effectifAutorise(effectifAutorise).effectifActuel(0).build();
        connu(postes, poste.getId(), poste);
        return poste;
    }

    // ─── Comptabilité, budget, achats, régies ───────────────────────────────

    @Test
    @DisplayName("ECRITURE : période clôturée refusée ; sinon écriture validée par le dernier valideur, événement publié")
    void ecriture() {
        EcritureRepository ecritures = depot(EcritureRepository.class);
        JournalRepository journaux = depot(JournalRepository.class);
        CompteRepository plan = depot(CompteRepository.class);
        PeriodeComptableRepository periodes = depot(PeriodeComptableRepository.class);
        TiersRepository tiers = depot(TiersRepository.class);
        ApplicationEventPublisher evenements = mock(ApplicationEventPublisher.class);
        EcritureAdapter adaptateur = service(EcritureAdapter.class, ecritures, journaux, plan, tiers, evenements, utils, workflow);
        ReflectionTestUtils.setField(adaptateur, "periodeComptableRepository", periodes);
        com.sodepa.erp.share.doublons.GenerateurDeCodes codes = mock(com.sodepa.erp.share.doublons.GenerateurDeCodes.class);
        when(codes.attribuer(eq("EC"), eq("seq_code_ecriture"), any(), any(), eq(6))).thenReturn("EC-2026-000001", "EC-2026-000002");
        ReflectionTestUtils.setField(adaptateur, "codes", codes);
        UUID journalId = UUID.randomUUID();
        connu(journaux, journalId, JournalEntity.builder().id(journalId).code(CodeJournal.HA).actif(true).build());
        when(plan.existsByCode(any())).thenReturn(true);
        when(periodes.findByCodePeriode("2026-03")).thenReturn(Optional.of(PeriodeComptableEntity.builder().statut("CLOTUREE").build()));
        EcritureCreateurCircuit createur = new EcritureCreateurCircuit(adaptateur,
                new com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles.RegleCreationEcriture(adaptateur, null),
                journaux, plan, tiers);
        com.sodepa.erp.workflow.application.creation.ControleCreation controle =
                new com.sodepa.erp.workflow.application.creation.ControleCreation(null, null);

        refuse("PERIODE_COMPTABLE_FERMEE", () -> controle.exigerSansDoublon(createur.regle(), ecriture(journalId, LocalDate.of(2026, 3, 15))));
        refuse("PERIODE_COMPTABLE_FERMEE", () -> createur.creer(ecriture(journalId, LocalDate.of(2026, 3, 15)), contexte));
        verify(ecritures, never()).save(any());

        when(ecritures.existsByNumeroPiece("EC-2026-000001")).thenReturn(true);
        createur.creer(ecriture(journalId, LocalDate.of(2026, 4, 2)), contexte);
        EcritureEntity creee = enregistre(ecritures, EcritureEntity.class);
        assertEquals("EC-2026-000002", creee.getNumeroPiece());
        assertEquals(StatutEcriture.VALIDE, creee.getStatut());
        assertEquals(checkerId, creee.getValidePar());
        assertEquals(2, creee.getLignes().size());
        verify(evenements).publishEvent(any(EcritureValidatedEvent.class));
    }

    private static CreationEcritureCircuit ecriture(UUID journalId, LocalDate date) {
        return new CreationEcritureCircuit(journalId, date, "Achat d'aliment", "601100", "401100", new BigDecimal("1000"), null);
    }

    @Test
    @DisplayName("BUDGET_EXERCICE : seul l'exercice suivant se prépare ; l'auteur et le valideur sont retenus par identifiant")
    void exerciceBudgetaire() {
        ExerciceBudgetaireRepository exercices = depot(ExerciceBudgetaireRepository.class);
        com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.regles.RegleCreationExercice regle =
                new com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.regles.RegleCreationExercice(exercices, horloge);
        ControleCreation controle = new ControleCreation(null, null);
        ExerciceBudgetaireCreateurCircuit createur = new ExerciceBudgetaireCreateurCircuit(service(
                ExerciceBudgetaireAdapter.class, exercices, horloge, json, workflow, utils, controle, regle,
                service(CircuitReferentielBudgetaire.class, horloge, workflow, utils)), regle);

        refuse("ANNEE_HORS_BORNES", () -> controle.exigerSansDoublon(createur.regle(),
                new CreationExerciceBudgetaireCircuit(AUJOURD_HUI.getYear() + 2)));

        createur.creer(new CreationExerciceBudgetaireCircuit(AUJOURD_HUI.getYear() + 1), contexte);
        ArgumentCaptor<ExerciceBudgetaireEntity> cree = ArgumentCaptor.forClass(ExerciceBudgetaireEntity.class);
        verify(exercices, atLeast(0)).save(cree.capture());
        verify(exercices, atLeast(0)).saveAndFlush(cree.capture());
        ExerciceBudgetaireEntity exercice = cree.getValue();
        assertEquals(EtatExercice.EN_PREPARATION, exercice.getEtat());
        assertEquals(makerId.toString(), exercice.getCreePar());
        assertEquals(checkerId.toString(), exercice.getValidePar());
    }

    @Test
    @DisplayName("MARCHE_DOSSIER : TVA en pourcentage, au taux en vigueur à défaut ; procédure déduite du montant TTC")
    void dossierDeCommande() {
        FournisseurRepository fournisseurs = depot(FournisseurRepository.class);
        MarcheDossierRepository dossiers = depot(MarcheDossierRepository.class);
        UUID fournisseurId = UUID.randomUUID();
        connu(fournisseurs, fournisseurId, FournisseurEntity.builder().id(fournisseurId).raisonSociale("Provende SA").build());
        ParametresEnVigueur seuils = mock(ParametresEnVigueur.class);
        when(seuils.trancheAchat(argThat(ttc -> ttc.compareTo(new BigDecimal("11925")) == 0), any()))
                .thenReturn(TrancheAchat.BON_COMMANDE);
        com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository besoins =
                depot(com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository.class);
        com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationMarcheDossier regle =
                new com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationMarcheDossier(dossiers, fournisseurs, besoins,
                        mock(com.sodepa.erp.budgetaire.ligne.application.LignesImputables.class));
        MarcheDossierCreateurCircuit createur = new MarcheDossierCreateurCircuit(
                service(AchatsService.class, fournisseurs, dossiers, besoins, parametres, seuils, horloge, workflow, json,
                        controle, regle), fournisseurs, besoins, regle);

        // Fournisseur inconnu à la saisie : il peut naître dans le même circuit, la création réelle le refuse.
        UUID inconnu = UUID.randomUUID();
        assertDoesNotThrow(() -> controle.exigerSansDoublon(createur.regle(), new CreationMarcheDossierCircuit("Aliment bétail",
                null, inconnu, null, null, null, "Tourteau de coton", BigDecimal.TEN, null, new BigDecimal("1000"), null)));
        refuse("FOURNISSEUR_INTROUVABLE", () -> createur.creer(new CreationMarcheDossierCircuit("Aliment bétail", null,
                inconnu, null, null, null, "Tourteau de coton", BigDecimal.TEN, null, new BigDecimal("1000"), null), contexte));
        verify(dossiers, never()).save(any());

        createur.creer(new CreationMarcheDossierCircuit("Aliment bétail", null, fournisseurId, null, null, null,
                "Tourteau de coton", BigDecimal.TEN, null, new BigDecimal("1000"), null), contexte);

        MarcheDossierEntity dossier = enregistre(dossiers, MarcheDossierEntity.class);
        assertEquals(0, new BigDecimal("10000").compareTo(dossier.getMontantHt()));
        assertEquals(0, new BigDecimal("1925").compareTo(dossier.getMontantTva()));
        assertEquals(TypeProcedureAchat.BON_COMMANDE, dossier.getTypeProcedure());
        assertTrue(dossier.getNumeroDossier().startsWith(dossier.getTypeProcedure().getPrefix() + "-"), dossier.getNumeroDossier());
    }

    @Test
    @DisplayName("REGIE_DEPENSE : plafond d'une menue dépense et solde contrôlés ; la caisse est débitée à la date saisie")
    void depenseDeRegie() {
        TresorerieRegieRepository regies = depot(TresorerieRegieRepository.class);
        TresorerieRegieDepenseRepository depenses = depot(TresorerieRegieDepenseRepository.class);
        UUID regieId = UUID.randomUUID();
        TresorerieRegieEntity regie = TresorerieRegieEntity.builder().id(regieId).code("REGIE_JAKIRI").actif(true)
                .soldeActuelFcfa(new BigDecimal("80000")).plafondAutoriseFcfa(new BigDecimal("500000")).build();
        connu(regies, regieId, regie);
        com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationDepenseRegie regle =
                new com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationDepenseRegie(depenses, regies, parametres,
                        mock(com.sodepa.erp.budgetaire.ligne.application.LignesImputables.class));
        RegieDepenseCreateurCircuit createur = new RegieDepenseCreateurCircuit(
                service(RegiesTresorerieService.class, regies, depenses, parametres, workflow, utils, json, controle, regle),
                regies, regle);

        refuse("PLAFOND_DEPENSE_DEPASSE", () -> controle.exigerSansDoublon(createur.regle(), depense(regieId, "100001")));
        refuse("SOLDE_REGIE_INSUFFISANT", () -> controle.exigerSansDoublon(createur.regle(), depense(regieId, "90000")));
        // Le solde a pu baisser pendant le circuit : la création réelle le contrôle à nouveau.
        refuse("SOLDE_REGIE_INSUFFISANT", () -> createur.creer(depense(regieId, "90000"), contexte));
        verify(depenses, never()).save(any());

        createur.creer(depense(regieId, "30000"), contexte);
        TresorerieRegieDepenseEntity depense = enregistre(depenses, TresorerieRegieDepenseEntity.class);
        assertEquals(AUJOURD_HUI.minusDays(2), depense.getDateDepense());
        assertTrue(depense.getNumeroPiece().startsWith("DEP-JAKIRI-"), depense.getNumeroPiece());
        assertEquals(0, new BigDecimal("50000").compareTo(regie.getSoldeActuelFcfa()));
    }

    @Test
    @DisplayName("REGIE_APPROVISIONNEMENT : régie active et plafond contrôlés ; numéro attribué à la création")
    void approvisionnementDeRegie() {
        TresorerieRegieRepository regies = depot(TresorerieRegieRepository.class);
        com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieApprovisionnementRepository approvs =
                depot(com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieApprovisionnementRepository.class);
        UUID regieId = UUID.randomUUID();
        TresorerieRegieEntity regie = TresorerieRegieEntity.builder().id(regieId).code("REGIE_JAKIRI").nom("Régie de Jakiri")
                .actif(true).soldeActuelFcfa(new BigDecimal("80000")).plafondAutoriseFcfa(new BigDecimal("500000")).build();
        connu(regies, regieId, regie);
        com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationApprovisionnementRegie regle =
                new com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationApprovisionnementRegie(approvs, regies);
        com.sodepa.erp.tresorerie.regies.infrastructure.adapter.circuit.RegieApprovisionnementCreateurCircuit createur =
                new com.sodepa.erp.tresorerie.regies.infrastructure.adapter.circuit.RegieApprovisionnementCreateurCircuit(
                        service(RegiesTresorerieService.class, regies, approvs, parametres, workflow, utils, json, controle, regle),
                        regies, regle);

        refuse("PLAFOND_REGIE_DEPASSE", () -> controle.exigerSansDoublon(createur.regle(), approvisionnement(regieId, "450000")));
        // Régie née dans le même circuit : rien n'est contrôlé à la saisie.
        assertDoesNotThrow(() -> controle.exigerSansDoublon(createur.regle(), approvisionnement(UUID.randomUUID(), "450000")));

        createur.creer(approvisionnement(regieId, "200000"), contexte);
        com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieApprovisionnementEntity demande = enregistre(approvs,
                com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieApprovisionnementEntity.class);
        assertTrue(demande.getNumeroDemande().startsWith("APPROV-JAKIRI-" + AUJOURD_HUI.getYear() + "-"), demande.getNumeroDemande());
        assertEquals(com.sodepa.erp.tresorerie.regies.infrastructure.entities.StatutApprovisionnementRegie.EN_ATTENTE_DAF,
                demande.getStatut());
    }

    private static com.sodepa.erp.tresorerie.regies.infrastructure.adapter.circuit.RegieApprovisionnementCreateurCircuit
            .CreationApprovisionnementRegieCircuit approvisionnement(UUID regieId, String montant) {
        return new com.sodepa.erp.tresorerie.regies.infrastructure.adapter.circuit.RegieApprovisionnementCreateurCircuit
                .CreationApprovisionnementRegieCircuit(regieId, new BigDecimal(montant), "Réapprovisionnement mensuel", null, null);
    }

    private static CreationDepenseRegieCircuit depense(UUID regieId, String montant) {
        return new CreationDepenseRegieCircuit(regieId, AUJOURD_HUI.minusDays(2), "Garage central", "Carburant", null, null,
                new BigDecimal(montant), null);
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    /** Service réel : les dépendances fournies à leur place, les autres simulées. */
    @SuppressWarnings("unchecked")
    private static <T> T service(Class<T> classe, Object... fournis) {
        Constructor<?> constructeur = classe.getDeclaredConstructors()[0];
        constructeur.setAccessible(true);
        List<Object> arguments = new ArrayList<>();
        for (Class<?> type : constructeur.getParameterTypes()) {
            Object fourni = null;
            for (Object f : fournis) {
                if (type.isInstance(f)) {
                    fourni = f;
                }
            }
            arguments.add(fourni != null ? fourni : mock(type));
        }
        try {
            return (T) constructeur.newInstance(arguments.toArray());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(classe.getSimpleName(), e);
        }
    }

    /** Dépôt vide : ses enregistrements reçoivent un identifiant, comme en base. */
    private static <T> T depot(Class<T> type) {
        return mock(type, inv -> inv.getMethod().getName().startsWith("save") && inv.getArguments().length == 1
                && !(inv.getArgument(0) instanceof Iterable<?>) ? identifier(inv) : RETURNS_DEFAULTS.answer(inv));
    }

    private static <E> E identifier(InvocationOnMock inv) {
        E entite = inv.getArgument(0);
        if (entite != null && ReflectionTestUtils.getField(entite, "id") == null) {
            ReflectionTestUtils.setField(entite, "id", UUID.randomUUID());
        }
        return entite;
    }

    private static <E> void connu(CrudRepository<E, UUID> depot, UUID id, E entite) {
        when(depot.findById(id)).thenReturn(Optional.of(entite));
        when(depot.existsById(id)).thenReturn(true);
    }

    /** Dernière entité enregistrée dans un dépôt. */
    private static <E> E enregistre(CrudRepository<E, UUID> depot, Class<E> type) {
        ArgumentCaptor<E> capture = ArgumentCaptor.forClass(type);
        verify(depot, atLeastOnce()).save(capture.capture());
        return capture.getValue();
    }

    private static void refuse(String code, Executable action) {
        assertEquals(code, assertThrows(ApiException.class, action).getCode());
    }
}
