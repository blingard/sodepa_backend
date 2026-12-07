package com.sodepa.erp.workflow.application;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.infrastructure.entities.TypeEtapeWorkflow;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeActeurDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowMetierEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Un circuit dont la dernière étape ne pourrait pas appliquer la décision est
 * refusé dès son enregistrement, plutôt que de bloquer la demande à la fin.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ControleDerniereEtapeCircuitTest {

    @Mock private UserManagementEnginePort moteur;
    @Mock private AffectationPosteRepository affectations;
    @Mock private ProfilPosteRepository profilsPostes;

    @InjectMocks private ControleDerniereEtapeCircuit controle;

    private UtilisateurEntity daf;
    private UtilisateurEntity chef;

    @BeforeEach
    void preparer() {
        daf = UtilisateurEntity.builder().id(UUID.randomUUID()).username("desire.wetjeng").build();
        chef = UtilisateurEntity.builder().id(UUID.randomUUID()).username("chef.comptable").build();
        when(moteur.resolveEffectivePermissions(daf.getId())).thenReturn(Set.of(Permissions.VALIDATE_OR_REJECT_BANK_INFO));
        when(moteur.resolveEffectivePermissions(chef.getId())).thenReturn(Set.of(Permissions.WORKFLOW_DECISION));
    }

    private static WorkflowDefinitionEntity circuit(String code, WorkflowEtapeDefinitionEntity... etapes) {
        WorkflowDefinitionEntity def = WorkflowDefinitionEntity.builder().id(UUID.randomUUID()).code(code)
                .etapes(new ArrayList<>(List.of(etapes))).build();
        return def;
    }

    private static WorkflowEtapeDefinitionEntity etape(int ordre, WorkflowEtapeActeurDefinitionEntity... acteurs) {
        return WorkflowEtapeDefinitionEntity.builder().id(UUID.randomUUID()).ordre(ordre).intitule("Étape " + ordre)
                .typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE).actif(true)
                .acteurs(new ArrayList<>(List.of(acteurs))).build();
    }

    private static WorkflowEtapeActeurDefinitionEntity acteur(UtilisateurEntity utilisateur) {
        return WorkflowEtapeActeurDefinitionEntity.builder().id(UUID.randomUUID()).utilisateur(utilisateur).actif(true).build();
    }

    private static WorkflowEtapeActeurDefinitionEntity acteur(PosteEntity poste) {
        return WorkflowEtapeActeurDefinitionEntity.builder().id(UUID.randomUUID()).poste(poste).actif(true).build();
    }

    @Test
    @DisplayName("le dernier valideur détient la permission de décision : le circuit passe")
    void valideurHabilite() {
        assertDoesNotThrow(() -> controle.verifier(circuit("WF-BANQUE", etape(1, acteur(chef)), etape(2, acteur(daf)))));
    }

    @Test
    @DisplayName("le dernier valideur ne la détient pas : 400 qui nomme l'acteur, la permission et l'objet")
    void valideurSansPermission() {
        RequeteInvalideException e = assertThrows(RequeteInvalideException.class,
                () -> controle.verifier(circuit("WF-BANQUE", etape(1, acteur(daf)), etape(2, acteur(chef)))));
        assertEquals("VALIDEUR_FINAL_SANS_PERMISSION", e.getCode());
        assertTrue(e.getMessage().contains("chef.comptable"), e.getMessage());
        assertTrue(e.getMessage().contains("VALIDATE_OR_REJECT_BANK_INFO"), e.getMessage());
        assertTrue(e.getMessage().contains("BANQUE"), e.getMessage());
    }

    @Test
    @DisplayName("seule la dernière étape active compte, et un acteur désactivé n'est pas contrôlé")
    void derniereEtapeActive() {
        WorkflowEtapeDefinitionEntity inactive = etape(3, acteur(chef));
        inactive.setActif(false);
        WorkflowEtapeActeurDefinitionEntity chefInactif = acteur(chef);
        chefInactif.setActif(false);
        assertDoesNotThrow(() -> controle.verifier(circuit("WF-BANQUE",
                etape(1, acteur(chef)), etape(2, acteur(daf), chefInactif), inactive)));
    }

    @Test
    @DisplayName("un acteur employé est contrôlé par son compte utilisateur")
    void acteurEmploye() {
        WorkflowEtapeActeurDefinitionEntity employe = WorkflowEtapeActeurDefinitionEntity.builder().id(UUID.randomUUID())
                .employe(EmployeEntity.builder().id(UUID.randomUUID()).utilisateur(chef).build()).actif(true).build();
        assertThrows(RequeteInvalideException.class, () -> controle.verifier(circuit("WF-BANQUE", etape(1, employe))));
    }

    @Test
    @DisplayName("un poste convient par ses permissions propres, un profil rattaché actif, ou un titulaire actif")
    void acteurPoste() {
        PosteEntity parPermission = PosteEntity.builder().id(UUID.randomUUID()).codePoste("P1")
                .permissions(Set.of(Permissions.VALIDATE_OR_REJECT_BANK_INFO)).build();
        assertDoesNotThrow(() -> controle.verifier(circuit("WF-BANQUE", etape(1, acteur(parPermission)))));

        PosteEntity parProfil = PosteEntity.builder().id(UUID.randomUUID()).codePoste("P2").permissions(Set.of()).build();
        when(profilsPostes.findByPosteId(parProfil.getId())).thenReturn(List.of(ProfilPosteEntity.builder().posteId(parProfil.getId())
                .profil(ProfilFonctionnelEntity.builder().code("PROFIL_DAF").actif(true)
                        .permissions(Set.of(Permissions.VALIDATE_OR_REJECT_BANK_INFO)).build()).build()));
        assertDoesNotThrow(() -> controle.verifier(circuit("WF-BANQUE", etape(1, acteur(parProfil)))));

        PosteEntity parTitulaire = PosteEntity.builder().id(UUID.randomUUID()).codePoste("P3").permissions(Set.of()).build();
        when(affectations.findByPosteIdAndStatut(parTitulaire.getId(), StatutAffectation.ACTIF))
                .thenReturn(List.of(AffectationPosteEntity.builder().employe(EmployeEntity.builder().id(UUID.randomUUID()).utilisateur(daf).build()).poste(parTitulaire).build()));
        assertDoesNotThrow(() -> controle.verifier(circuit("WF-BANQUE", etape(1, acteur(parTitulaire)))));
    }

    @Test
    @DisplayName("un poste dont le profil est désactivé et sans titulaire habilité est refusé")
    void posteSansPermission() {
        PosteEntity poste = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_CHEF_COMPTABLE").permissions(Set.of()).build();
        when(profilsPostes.findByPosteId(poste.getId())).thenReturn(List.of(ProfilPosteEntity.builder().posteId(poste.getId())
                .profil(ProfilFonctionnelEntity.builder().code("PROFIL_DAF").actif(false)
                        .permissions(Set.of(Permissions.VALIDATE_OR_REJECT_BANK_INFO)).build()).build()));
        when(affectations.findByPosteIdAndStatut(poste.getId(), StatutAffectation.ACTIF))
                .thenReturn(List.of(AffectationPosteEntity.builder().employe(EmployeEntity.builder().id(UUID.randomUUID()).utilisateur(chef).build()).poste(poste).build()));

        RequeteInvalideException e = assertThrows(RequeteInvalideException.class,
                () -> controle.verifier(circuit("WF-BANQUE", etape(1, acteur(poste)))));
        assertTrue(e.getMessage().contains("le poste POSTE_CHEF_COMPTABLE"), e.getMessage());
    }

    @Test
    @DisplayName("ne sont pas contrôlés : acteur désigné par règle, étape automatique, objet inconnu ou sans permission de décision")
    void horsControle() {
        WorkflowEtapeActeurDefinitionEntity parRegle = WorkflowEtapeActeurDefinitionEntity.builder().id(UUID.randomUUID())
                .valeurAssignation("N+1").actif(true).build();
        assertDoesNotThrow(() -> controle.verifier(circuit("WF-BANQUE", etape(1, parRegle))));

        WorkflowEtapeDefinitionEntity auto = etape(2, acteur(chef));
        auto.setTypeEtape(TypeEtapeWorkflow.CONTROLE_AUTO);
        assertDoesNotThrow(() -> controle.verifier(circuit("WF-BANQUE", etape(1, acteur(daf)), auto)));

        assertDoesNotThrow(() -> controle.verifier(circuit("WF-NOTE-DE-SERVICE", etape(1, acteur(chef)))));
        assertDoesNotThrow(() -> controle.verifier(circuit("WF-FORMATION_PLAN", etape(1, acteur(chef)))));
        verifyNoInteractions(profilsPostes, affectations);
    }

    @Test
    @DisplayName("l'objet du circuit vient du code métier, sinon du code du circuit (WF-METIER-X, WF-X ou X)")
    void objetDuCircuit() {
        WorkflowDefinitionEntity parMetier = circuit("WF-QUELCONQUE");
        parMetier.setMetier(WorkflowMetierEntity.builder().code("tiers").build());
        assertEquals(Optional.of(MakerCheckerEntityName.TIERS), ControleDerniereEtapeCircuit.objetDuCircuit(parMetier));

        assertEquals(Optional.of(MakerCheckerEntityName.BUDGET_LIGNE),
                ControleDerniereEtapeCircuit.objetDuCircuit(circuit("WF-METIER-BUDGET_LIGNE")));
        assertEquals(Optional.of(MakerCheckerEntityName.POSTE), ControleDerniereEtapeCircuit.objetDuCircuit(circuit("WF-POSTE")));
        assertEquals(Optional.of(MakerCheckerEntityName.JOURNAL), ControleDerniereEtapeCircuit.objetDuCircuit(circuit("JOURNAL")));
        assertEquals(Optional.empty(), ControleDerniereEtapeCircuit.objetDuCircuit(circuit("WF-RECRUTEMENT")));
        assertEquals(Optional.empty(), ControleDerniereEtapeCircuit.objetDuCircuit(circuit(null)));
    }
}
