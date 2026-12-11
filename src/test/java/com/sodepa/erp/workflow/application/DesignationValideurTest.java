package com.sodepa.erp.workflow.application;

import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.application.DesignationValideur.Valideur;
import com.sodepa.erp.workflow.infrastructure.entities.StrategieAssignation;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeActeurDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/** Le poste désigne le valideur ; la personne est celle qui l'occupe. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DesignationValideurTest {

    private static final Set<Permissions> DECIDER = Set.of(Permissions.WORKFLOW_DECISION);

    @Mock private PostesOccupes postesOccupes;
    @Mock private PosteRepository postes;
    @Mock private EmployeRepository employes;
    @Mock private UserRepository comptes;
    @Mock private UserManagementEnginePort droits;

    @InjectMocks private DesignationValideur designation;

    private PosteEntity dg;
    private PosteEntity daf;
    private PosteEntity comptable;
    private EmployeEntity agentDg;
    private EmployeEntity agentDaf;
    private EmployeEntity agentComptable;
    private EmployeEntity auteur;

    @BeforeEach
    void preparer() {
        when(droits.resolveEffectivePermissions(any())).thenReturn(Set.of(Permissions.WORKFLOW_DECISION));
        dg = poste("POSTE_DG", null);
        daf = poste("POSTE_DIRECTEUR_DAF", dg);
        comptable = poste("POSTE_CHEF_COMPTA", daf);
        agentDg = occupant(dg);
        agentDaf = occupant(daf);
        agentComptable = occupant(comptable);
        auteur = employe();
    }

    private PosteEntity poste(String code, PosteEntity superieur) {
        PosteEntity p = PosteEntity.builder().id(UUID.randomUUID()).codePoste(code).intitule(code)
                .posteSuperieur(superieur).build();
        when(postes.findByCodePoste(code)).thenReturn(Optional.of(p));
        return p;
    }

    private EmployeEntity employe() {
        EmployeEntity e = new EmployeEntity();
        e.setId(UUID.randomUUID());
        e.setUtilisateur(UtilisateurEntity.builder().id(UUID.randomUUID()).username("u" + e.getId()).actif(true).build());
        return e;
    }

    private EmployeEntity occupant(PosteEntity poste) {
        EmployeEntity e = employe();
        when(postesOccupes.titulaires(poste.getId())).thenReturn(List.of(e));
        when(postesOccupes.posteActuel(e.getId())).thenReturn(Optional.of(poste));
        return e;
    }

    private WorkflowInstanceEntity dossierDe(EmployeEntity agent) {
        return WorkflowInstanceEntity.builder().id(UUID.randomUUID())
                .initiateur(agent.getUtilisateur()).initiateurEmploye(agent).build();
    }

    private static WorkflowEtapeActeurDefinitionEntity.WorkflowEtapeActeurDefinitionEntityBuilder acteur() {
        return WorkflowEtapeActeurDefinitionEntity.builder().strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE);
    }

    private Optional<Valideur> designer(EmployeEntity agent, WorkflowEtapeActeurDefinitionEntity acteur) {
        return designation.designer(dossierDe(agent), acteur, DECIDER);
    }

    private void assertTacheDe(PosteEntity poste, EmployeEntity agent, Optional<Valideur> obtenu) {
        assertTrue(obtenu.isPresent());
        assertSame(poste, obtenu.get().poste());
        assertSame(agent, obtenu.get().employe());
        assertSame(agent.getUtilisateur(), obtenu.get().compte());
    }

    @Test
    @DisplayName("le poste l'emporte sur la personne nommée à côté")
    void posteAvantPersonne() {
        assertTacheDe(daf, agentDaf, designer(auteur, acteur().poste(daf).employe(employe()).build()));
        assertTacheDe(daf, agentDaf, designer(auteur, acteur().valeurAssignation("POSTE_DIRECTEUR_DAF").employe(employe()).build()));
    }

    @Test
    @DisplayName("parmi plusieurs occupants, la personne nommée est préférée, sinon le titulaire")
    void plusieursOccupants() {
        EmployeEntity interimaire = employe();
        when(postesOccupes.titulaires(daf.getId())).thenReturn(List.of(agentDaf, interimaire));
        assertTacheDe(daf, agentDaf, designer(auteur, acteur().poste(daf).build()));
        assertTacheDe(daf, interimaire, designer(auteur, acteur().poste(daf).employe(interimaire).build()));
    }

    @Test
    @DisplayName("le poste se reconnaît à son code ou à sa fonction, jamais par ressemblance")
    void codeExact() {
        for (String valeur : List.of("POSTE_DIRECTEUR_DAF", "DIRECTEUR_DAF", "directeur_daf")) {
            assertTacheDe(daf, agentDaf, designer(auteur, acteur().valeurAssignation(valeur).build()));
        }
        assertTacheDe(comptable, agentComptable, designer(auteur, acteur().valeurAssignation("CHEF_SERVICE_COMPTABLE").build()));
        assertTrue(designer(auteur, acteur().valeurAssignation("DIRECTEUR").build()).isEmpty());
        assertTrue(designer(auteur, acteur().valeurAssignation("DAF").build()).isEmpty());
    }

    @Test
    @DisplayName("si l'auteur occupe le poste, la tâche remonte au supérieur")
    void auteurOccupeLePoste() {
        Optional<Valideur> obtenu = designer(agentDaf, acteur().poste(daf).build());
        assertTacheDe(dg, agentDg, obtenu);
        assertSame(daf, obtenu.orElseThrow().remplace());
        assertTrue(designer(agentDg, acteur().poste(dg).build()).isEmpty());
    }

    @Test
    @DisplayName("un poste vacant, ou tenu par un compte désactivé, remonte au supérieur")
    void posteVacant() {
        when(postesOccupes.titulaires(comptable.getId())).thenReturn(List.of());
        assertTacheDe(daf, agentDaf, designer(auteur, acteur().poste(comptable).build()));
        agentDaf.getUtilisateur().setActif(false);
        assertTacheDe(dg, agentDg, designer(auteur, acteur().poste(comptable).build()));
    }

    @Test
    @DisplayName("sans le droit d'appliquer la décision, la tâche remonte à qui le détient")
    void sansPermission() {
        Set<Permissions> requises = Set.of(Permissions.WORKFLOW_DECISION, Permissions.VALIDATE_EMPLOYE);
        assertTrue(designation.designer(dossierDe(auteur), acteur().poste(daf).build(), requises).isEmpty());
        when(droits.resolveEffectivePermissions(agentDg.getUtilisateur().getId())).thenReturn(requises);
        assertTacheDe(dg, agentDg, designation.designer(dossierDe(auteur), acteur().poste(daf).build(), requises));
    }

    @Test
    @DisplayName("le supérieur hiérarchique se lit dans le poste de l'auteur")
    void hierarchie() {
        assertTacheDe(daf, agentDaf, designer(agentComptable, WorkflowEtapeActeurDefinitionEntity.builder()
                .strategieAssignation(StrategieAssignation.MANAGER_N1).valeurAssignation("SUPERVISEUR_DIRECT").build()));
        assertTacheDe(dg, agentDg, designer(agentComptable, WorkflowEtapeActeurDefinitionEntity.builder()
                .strategieAssignation(StrategieAssignation.MANAGER_N2).build()));
    }

    @Test
    @DisplayName("le directeur de ranch est celui du ranch de l'auteur")
    void directeurDuSite() {
        PosteEntity faro = poste("POSTE_DIR_RANCH_FARO", dg);
        EmployeEntity directeur = occupant(faro);
        auteur.setUniteOrganisationnelle(UniteOrganisationnelleEntity.builder().id(UUID.randomUUID()).code("PARC_3")
                .parent(UniteOrganisationnelleEntity.builder().id(UUID.randomUUID()).code("RANCH_FARO").build()).build());
        assertTacheDe(faro, directeur, designer(auteur, acteur().valeurAssignation("DIRECTEUR_RANCH").build()));
    }

    @Test
    @DisplayName("sans poste indiqué, la personne nommée valide, au titre du poste qu'elle occupe ; jamais l'auteur")
    void personneSansPoste() {
        assertTacheDe(daf, agentDaf, designer(auteur, acteur().employe(agentDaf).build()));
        EmployeEntity sansPoste = employe();
        Optional<Valideur> obtenu = designer(auteur, acteur().employe(sansPoste).build());
        assertSame(sansPoste, obtenu.orElseThrow().employe());
        assertNull(obtenu.orElseThrow().poste());
        assertTrue(designer(auteur, acteur().employe(auteur).build()).isEmpty());
    }

    @Test
    @DisplayName("le DG, auteur, est l'autorité finale de l'étape qui lui revient : le système la valide")
    void dgAutoriteFinale() {
        WorkflowEtapeActeurDefinitionEntity etapeDg = acteur().poste(dg).build();
        WorkflowEtapeActeurDefinitionEntity etapeDaf = acteur().poste(daf).build();
        when(droits.resolveEffectivePermissions(agentDaf.getUtilisateur().getId())).thenReturn(Set.of());

        assertTrue(designation.auteurAutoriteFinale(dossierDe(agentDg), etapeDg, DECIDER));
        assertTrue(designation.auteurAutoriteFinale(dossierDe(agentDg), etapeDaf, DECIDER));
        // Un autre auteur, ou un DG sans le droit de décider : personne ne valide d'office.
        assertFalse(designation.auteurAutoriteFinale(dossierDe(auteur), etapeDg, DECIDER));
        when(droits.resolveEffectivePermissions(agentDg.getUtilisateur().getId())).thenReturn(Set.of());
        assertFalse(designation.auteurAutoriteFinale(dossierDe(agentDg), etapeDg, DECIDER));
    }
}
