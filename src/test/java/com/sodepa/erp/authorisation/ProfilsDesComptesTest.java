package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.adapter.ComptesRacines;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * US-HAB-001 : seul un compte hors employé reçoit un profil. Le compte d'un
 * employé reçoit ses droits de son poste ; le profil « Administration
 * initiale » ne va qu'aux comptes racines. Un profil attribué se retire.
 */
class ProfilsDesComptesTest {

    private final ProfilFonctionnelRepository profilRepo = mock(ProfilFonctionnelRepository.class);
    private final AffectationProfilUtilisateurRepository affProfilRepo = mock(AffectationProfilUtilisateurRepository.class);
    private final RegleSodRepository regleRepo = mock(RegleSodRepository.class);
    private final UserRepository userRepo = mock(UserRepository.class);
    private final UserManagementEnginePort moteur = mock(UserManagementEnginePort.class);

    private IamGouvernanceService iam;
    private final ProfilFonctionnelEntity consultation = ProfilFonctionnelEntity.builder().id(UUID.randomUUID())
            .code("PROFIL_CONSULTATION_COMPTABLE").libelle("Consultation comptable")
            .permissions(new HashSet<>(Set.of(Permissions.VIEW_ECRITURE))).actif(true).build();

    @BeforeEach
    void preparer() {
        // Sans session ni UtilsService : le contrôle d'habilitation est éprouvé par les tests de couverture des routes.
        iam = new IamGouvernanceService(profilRepo, affProfilRepo, regleRepo, userRepo, null, null,
                mock(ProfilPosteRepository.class), mock(PosteRepository.class), mock(AffectationPosteRepository.class));
        ReflectionTestUtils.setField(iam, "userManagementEnginePort", moteur);
        when(profilRepo.findByCodeIgnoreCase("PROFIL_CONSULTATION_COMPTABLE")).thenReturn(Optional.of(consultation));
        when(regleRepo.findByActifTrueOrderByCodeRegleAsc()).thenReturn(List.of());
        when(moteur.resolveEffectivePermissions(any())).thenReturn(Set.of());
        when(affProfilRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private UtilisateurEntity compte(String username, NatureCompte nature, LocalDate finAcces) {
        UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID()).username(username)
                .natureCompte(nature).finAcces(finAcces).actif(true).build();
        when(userRepo.findById(compte.getId())).thenReturn(Optional.of(compte));
        return compte;
    }

    @Test
    @DisplayName("un profil attribué au compte d'un employé est refusé (409), rien n'est enregistré")
    void refuseSurUnCompteEmploye() {
        UtilisateurEntity paul = compte("paul.mbarga", NatureCompte.EMPLOYE, null);

        ConflitMetierException refus = assertThrows(ConflitMetierException.class, () -> iam.affecterProfilAUtilisateur(
                paul.getId(), "PROFIL_CONSULTATION_COMPTABLE", null, null, null, null));

        assertEquals("PROFIL_SUR_COMPTE_EMPLOYE", refus.getCode());
        assertEquals("Le compte d'un employé reçoit ses droits de son poste : on ne lui attribue pas de profil.", refus.getMessage());
        verify(affProfilRepo, never()).save(any());
    }

    @Test
    @DisplayName("un compte hors employé reçoit le profil ; sans terme demandé, il court jusqu'à la fin d'accès")
    void accepteSurUnCompteHorsEmploye() {
        LocalDate finAcces = LocalDate.now().plusMonths(4);
        UtilisateurEntity ewane = compte("m.ewane", NatureCompte.HORS_EMPLOYE, finAcces);

        AffectationProfilUtilisateurEntity attribution = iam.affecterProfilAUtilisateur(
                ewane.getId(), "PROFIL_CONSULTATION_COMPTABLE", null, null, null, null);

        assertEquals(finAcces, attribution.getDateFin());
        assertEquals(ewane.getId(), attribution.getUtilisateurId());
        verify(moteur).evictAuthCache(ewane.getId());
    }

    @Test
    @DisplayName("le profil « Administration initiale » ne va qu'aux comptes racines")
    void administrationInitialeReservee() {
        UtilisateurEntity ewane = compte("m.ewane", NatureCompte.HORS_EMPLOYE, LocalDate.now().plusMonths(4));
        when(profilRepo.findByCodeIgnoreCase(ComptesRacines.CODE_PROFIL)).thenReturn(Optional.of(ProfilFonctionnelEntity.builder()
                .id(UUID.randomUUID()).code(ComptesRacines.CODE_PROFIL).libelle("Administration initiale")
                .permissions(new HashSet<>(Set.of(Permissions.values()))).actif(true).build()));

        ConflitMetierException refus = assertThrows(ConflitMetierException.class, () -> iam.affecterProfilAUtilisateur(
                ewane.getId(), ComptesRacines.CODE_PROFIL, null, null, null, null));
        assertEquals("PROFIL_RESERVE_AUX_RACINES", refus.getCode());
    }

    @Test
    @DisplayName("retirer un profil le clôt à la date du jour et invalide le cache des droits")
    void retrait() {
        UUID compteId = UUID.randomUUID();
        AffectationProfilUtilisateurEntity attribution = AffectationProfilUtilisateurEntity.builder().id(UUID.randomUUID())
                .utilisateurId(compteId).profil(consultation).dateDebut(LocalDate.now().minusDays(3)).actif(true).build();
        when(affProfilRepo.findById(attribution.getId())).thenReturn(Optional.of(attribution));

        iam.retirerProfilDUtilisateur(compteId, attribution.getId());

        assertFalse(attribution.isActif());
        assertEquals(LocalDate.now(), attribution.getDateFin());
        verify(moteur).evictAuthCache(compteId);
    }

    @Test
    @DisplayName("une attribution d'un autre compte ne se retire pas par celui-ci (404)")
    void retraitSurUnAutreCompte() {
        AffectationProfilUtilisateurEntity attribution = AffectationProfilUtilisateurEntity.builder().id(UUID.randomUUID())
                .utilisateurId(UUID.randomUUID()).profil(consultation).dateDebut(LocalDate.now()).actif(true).build();
        when(affProfilRepo.findById(attribution.getId())).thenReturn(Optional.of(attribution));

        assertThrows(RessourceIntrouvableException.class,
                () -> iam.retirerProfilDUtilisateur(UUID.randomUUID(), attribution.getId()));
        assertTrue(attribution.isActif());
    }

    @Test
    @DisplayName("#208 : un profil déjà attribué au compte est refusé (409)")
    void profilDejaAttribue() {
        UtilisateurEntity ewane = compte("m.ewane", NatureCompte.HORS_EMPLOYE, LocalDate.now().plusMonths(4));
        when(affProfilRepo.findByUtilisateurIdAndActifTrue(ewane.getId())).thenReturn(List.of(
                AffectationProfilUtilisateurEntity.builder().id(UUID.randomUUID()).utilisateurId(ewane.getId())
                        .profil(consultation).dateDebut(LocalDate.now().minusDays(5)).actif(true).build()));

        ConflitMetierException refus = assertThrows(ConflitMetierException.class, () -> iam.affecterProfilAUtilisateur(
                ewane.getId(), "PROFIL_CONSULTATION_COMPTABLE", null, null, null, null));
        assertEquals("PROFIL_DEJA_ATTRIBUE", refus.getCode());
        verify(affProfilRepo, never()).save(any());
    }

    @Test
    @DisplayName("#208 : un compte dont la fin d'accès est passée ne reçoit plus de profil (409), et un terme ne la dépasse pas")
    void finDAcces() {
        UtilisateurEntity echu = compte("echu", NatureCompte.HORS_EMPLOYE, LocalDate.now().minusDays(1));
        ConflitMetierException refus = assertThrows(ConflitMetierException.class, () -> iam.affecterProfilAUtilisateur(
                echu.getId(), "PROFIL_CONSULTATION_COMPTABLE", null, null, null, null));
        assertEquals("FIN_ACCES_ECHUE", refus.getCode());

        LocalDate finAcces = LocalDate.now().plusMonths(2);
        UtilisateurEntity ewane = compte("m.ewane", NatureCompte.HORS_EMPLOYE, finAcces);
        AffectationProfilUtilisateurEntity attribution = iam.affecterProfilAUtilisateur(
                ewane.getId(), "PROFIL_CONSULTATION_COMPTABLE", null, null, null, finAcces.plusYears(1));
        assertEquals(finAcces, attribution.getDateFin());
    }

    @Test
    @DisplayName("#208 : le valideur ne s'attribue pas un profil à lui-même (409)")
    void valideurBeneficiaire() {
        UtilisateurEntity ewane = compte("m.ewane", NatureCompte.HORS_EMPLOYE, LocalDate.now().plusMonths(4));
        com.sodepa.erp.share.UtilsService utils = mock(com.sodepa.erp.share.UtilsService.class);
        when(utils.getCurrentUserIdOrNull()).thenReturn(ewane.getId());
        ReflectionTestUtils.setField(iam, "utilsService", utils);

        ConflitMetierException refus = assertThrows(ConflitMetierException.class, () -> iam.affecterProfilAUtilisateur(
                ewane.getId(), "PROFIL_CONSULTATION_COMPTABLE", null, null, null, null));
        assertEquals("AUTO_ATTRIBUTION_INTERDITE", refus.getCode());
        verify(affProfilRepo, never()).save(any());
    }
}
