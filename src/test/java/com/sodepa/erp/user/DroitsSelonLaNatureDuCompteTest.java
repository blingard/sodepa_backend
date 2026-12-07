package com.sodepa.erp.user;

import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.*;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.share.FileStorageService;
import com.sodepa.erp.user.application.outputs.HabilitationOutput;
import com.sodepa.erp.user.application.outputs.HabilitationOutput.TypeProvenance;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

/**
 * US-HAB-001 : les droits d'un compte dépendent de sa nature. L'employé reçoit
 * ceux de son poste (permissions et profils du poste), d'une délégation et de
 * ses dérogations ; le compte hors employé, ceux de ses profils et de ses
 * dérogations. Une donnée hors modèle (profil attribué au compte d'un employé,
 * poste ou délégation d'un compte hors employé) ne donne rien.
 */
class DroitsSelonLaNatureDuCompteTest {

    private final UserRepository userRepo = mock(UserRepository.class);
    private final AffectationPosteRepository affPosteRepo = mock(AffectationPosteRepository.class);
    private final DelegationPouvoirRepository delRepo = mock(DelegationPouvoirRepository.class);
    private final DerogationPermissionRepository derRepo = mock(DerogationPermissionRepository.class);
    private final AffectationProfilUtilisateurRepository affProfilRepo = mock(AffectationProfilUtilisateurRepository.class);
    private final ProfilPosteRepository profilPosteRepo = mock(ProfilPosteRepository.class);

    private UserManagementEngine moteur;
    private PosteEntity posteBudget;

    @BeforeEach
    void preparer() {
        moteur = new UserManagementEngine(userRepo, mock(FileStorageService.class), affPosteRepo, delRepo, derRepo);
        ReflectionTestUtils.setField(moteur, "affectationProfilRepository", affProfilRepo);
        ReflectionTestUtils.setField(moteur, "profilPosteRepository", profilPosteRepo);
        posteBudget = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_CHEF_BUDGET").intitule("Chef Service Budget")
                .permissions(new HashSet<>(Set.of(Permissions.BUDGET_CLOTURE_EXERCICE))).build();
        when(profilPosteRepo.findByPosteIdIn(anyCollection())).thenReturn(List.of(ProfilPosteEntity.builder()
                .posteId(posteBudget.getId()).profil(profil("Préparation budgétaire", Permissions.ENGAGE_BUDGET)).build()));
    }

    private static ProfilFonctionnelEntity profil(String libelle, Permissions... permissions) {
        return ProfilFonctionnelEntity.builder().id(UUID.randomUUID()).code(libelle.toUpperCase()).libelle(libelle)
                .permissions(new HashSet<>(Set.of(permissions))).actif(true).build();
    }

    private UtilisateurEntity compte(NatureCompte nature) {
        UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID()).username("u" + nature)
                .nom("Mbarga").prenom("Paul").natureCompte(nature).actif(true).build();
        when(userRepo.findById(compte.getId())).thenReturn(Optional.of(compte));
        return compte;
    }

    private void occupe(UtilisateurEntity compte, PosteEntity poste) {
        when(affPosteRepo.findByEmployeUtilisateurIdAndStatut(compte.getId(), StatutAffectation.ACTIF)).thenReturn(List.of(
                AffectationPosteEntity.builder().employe(EmployeEntity.builder().id(UUID.randomUUID()).utilisateur(compte).build()).poste(poste)
                        .dateDebut(LocalDate.now().minusYears(1)).statut(StatutAffectation.ACTIF).build()));
    }

    private void profilAttribue(UtilisateurEntity compte, ProfilFonctionnelEntity profil, LocalDate fin) {
        when(affProfilRepo.findByUtilisateurIdAndActifTrue(compte.getId())).thenReturn(List.of(
                AffectationProfilUtilisateurEntity.builder().utilisateurId(compte.getId()).profil(profil)
                        .dateDebut(LocalDate.now().minusDays(1)).dateFin(fin).actif(true).build()));
    }

    private void derogation(UtilisateurEntity compte, Permissions permission) {
        when(derRepo.findByUtilisateurIdAndStatut(compte.getId(), StatutDerogation.ACTIVE)).thenReturn(List.of(
                DerogationPermissionEntity.builder().utilisateur(compte).permission(permission)
                        .dateDebut(Instant.now().minus(1, ChronoUnit.DAYS)).dateFin(Instant.now().plus(5, ChronoUnit.DAYS))
                        .referenceDecision("DEC-2026-014").statut(StatutDerogation.ACTIVE).build()));
    }

    @Test
    @DisplayName("employé : droits du poste et de ses profils, plus ses dérogations ; un profil attribué au compte ne compte pas")
    void employe() {
        UtilisateurEntity paul = compte(NatureCompte.EMPLOYE);
        occupe(paul, posteBudget);
        profilAttribue(paul, profil("Consultation comptable", Permissions.VIEW_ECRITURE), null);
        derogation(paul, Permissions.VALIDATE_EMPLOYE);

        assertEquals(EnumSet.of(Permissions.BUDGET_CLOTURE_EXERCICE, Permissions.ENGAGE_BUDGET, Permissions.VALIDATE_EMPLOYE),
                moteur.resolveEffectivePermissions(paul.getId()));
    }

    @Test
    @DisplayName("hors employé : droits de ses profils et de ses dérogations ; un poste ou une délégation ne comptent pas")
    void horsEmploye() {
        UtilisateurEntity ewane = compte(NatureCompte.HORS_EMPLOYE);
        occupe(ewane, posteBudget);
        UtilisateurEntity dg = compte(NatureCompte.EMPLOYE);
        occupe(dg, posteBudget);
        when(delRepo.findByDelegataireIdAndStatut(ewane.getId(), StatutDelegation.ACTIVE)).thenReturn(List.of(
                DelegationPouvoirEntity.builder().delegant(dg).delegataire(ewane)
                        .dateDebut(Instant.now().minus(1, ChronoUnit.DAYS)).statut(StatutDelegation.ACTIVE).build()));
        profilAttribue(ewane, profil("Consultation comptable", Permissions.VIEW_ECRITURE), LocalDate.now().plusMonths(3));
        derogation(ewane, Permissions.AUDIT_GLOBAL_READ);

        assertEquals(EnumSet.of(Permissions.VIEW_ECRITURE, Permissions.AUDIT_GLOBAL_READ),
                moteur.resolveEffectivePermissions(ewane.getId()));
        verify(affPosteRepo, never()).findByEmployeUtilisateurIdAndStatut(ewane.getId(), StatutAffectation.ACTIF);
        verify(delRepo, never()).findByDelegataireIdAndStatut(any(), any());
    }

    @Test
    @DisplayName("un profil échu ne donne plus rien au compte hors employé")
    void profilEchu() {
        UtilisateurEntity ewane = compte(NatureCompte.HORS_EMPLOYE);
        profilAttribue(ewane, profil("Consultation comptable", Permissions.VIEW_ECRITURE), LocalDate.now().minusDays(1));

        assertEquals(Set.of(), moteur.resolveEffectivePermissions(ewane.getId()));
    }

    @Test
    @DisplayName("la délégation transmet les droits du poste d'un employé délégant à un employé délégataire")
    void delegationEntreEmployes() {
        UtilisateurEntity chef = compte(NatureCompte.EMPLOYE);
        occupe(chef, posteBudget);
        UtilisateurEntity adjoint = compte(NatureCompte.EMPLOYE);
        when(delRepo.findByDelegataireIdAndStatut(adjoint.getId(), StatutDelegation.ACTIVE)).thenReturn(List.of(
                DelegationPouvoirEntity.builder().delegant(chef).delegataire(adjoint)
                        .dateDebut(Instant.now().minus(1, ChronoUnit.DAYS)).statut(StatutDelegation.ACTIVE).build()));

        assertEquals(EnumSet.of(Permissions.BUDGET_CLOTURE_EXERCICE, Permissions.ENGAGE_BUDGET),
                moteur.resolveEffectivePermissions(adjoint.getId()));
    }

    @Test
    @DisplayName("chaque habilitation donne ses provenances : poste, profil du poste, dérogation")
    void provenances() {
        UtilisateurEntity paul = compte(NatureCompte.EMPLOYE);
        occupe(paul, posteBudget);
        derogation(paul, Permissions.BUDGET_CLOTURE_EXERCICE);

        Map<Permissions, List<HabilitationOutput.Provenance>> parPermission = new EnumMap<>(Permissions.class);
        moteur.resolveHabilitations(paul.getId()).forEach(h -> parPermission.put(h.permission(), h.provenances()));

        assertEquals(List.of(Permissions.BUDGET_CLOTURE_EXERCICE, Permissions.ENGAGE_BUDGET).stream().sorted().toList(),
                new ArrayList<>(parPermission.keySet()));
        assertEquals(List.of(TypeProvenance.POSTE, TypeProvenance.DEROGATION),
                parPermission.get(Permissions.BUDGET_CLOTURE_EXERCICE).stream().map(HabilitationOutput.Provenance::type).toList());
        HabilitationOutput.Provenance profilDuPoste = parPermission.get(Permissions.ENGAGE_BUDGET).get(0);
        assertEquals(TypeProvenance.PROFIL_DE_POSTE, profilDuPoste.type());
        assertEquals("Préparation budgétaire (poste Chef Service Budget)", profilDuPoste.libelle());
    }
}
