package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.ContratTravailEntity;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.repo.ContratTravailRepository;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

/**
 * RG-HAB-009 : à la sortie d'un employé, la revue de nuit désactive son compte
 * et clôt ses affectations. Le compte n'est jamais réattribué ; le poste se
 * libère pour un successeur, qui recevra son propre compte.
 */
class SortieRhClotLesAffectationsTest {

    private final UserRepository users = mock(UserRepository.class);
    private final ContratTravailRepository contrats = mock(ContratTravailRepository.class);
    private final AffectationPosteRepository affectations = mock(AffectationPosteRepository.class);

    private final IamGouvernanceService iam = new IamGouvernanceService(mock(ProfilFonctionnelRepository.class),
            mock(AffectationProfilUtilisateurRepository.class), mock(RegleSodRepository.class), users, contrats, null,
            mock(ProfilPosteRepository.class), mock(PosteRepository.class), affectations);

    @Test
    @DisplayName("contrat résilié : compte désactivé, affectations closes au jour de la revue, effectif du poste recompté")
    void sortieClotLesAffectations() {
        LocalDate aujourdhui = LocalDate.now();
        UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID()).username("paul.mbarga")
                .natureCompte(NatureCompte.EMPLOYE).actif(true).build();
        EmployeEntity paul = EmployeEntity.builder().id(UUID.randomUUID()).matricule("SOD-0101").utilisateur(compte).build();
        PosteEntity daf = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_DAF").effectifActuel(1).build();
        PosteEntity dg = PosteEntity.builder().id(UUID.randomUUID()).codePoste("POSTE_DG").effectifActuel(1).build();
        AffectationPosteEntity titulaire = AffectationPosteEntity.builder().id(UUID.randomUUID()).employe(paul).poste(daf)
                .typeAffectation(TypeAffectation.TITULAIRE).dateDebut(aujourdhui.minusYears(3)).statut(StatutAffectation.ACTIF).build();
        AffectationPosteEntity interim = AffectationPosteEntity.builder().id(UUID.randomUUID()).employe(paul).poste(dg)
                .typeAffectation(TypeAffectation.INTERIMAIRE).dateDebut(aujourdhui.minusMonths(1))
                .dateFin(aujourdhui.plusMonths(2)).statut(StatutAffectation.ACTIF).build();

        when(users.findByActifTrueAndFinAccesBefore(aujourdhui)).thenReturn(List.of());
        when(contrats.findContratsEchusPourUtilisateursActifs(eq(aujourdhui), anyCollection())).thenReturn(List.of(
                ContratTravailEntity.builder().id(UUID.randomUUID()).numeroContrat("CT-2023-0042").employe(paul).build()));
        when(affectations.findByEmployeIdAndStatut(paul.getId(), StatutAffectation.ACTIF)).thenReturn(List.of(titulaire, interim));
        when(affectations.countByPosteIdAndStatut(any(), eq(StatutAffectation.ACTIF))).thenReturn(0L);

        iam.executerRevueAutomatiqueComptesEtSortiesRh();

        assertFalse(compte.isActif());
        assertEquals("DESACTIVE_SORTIE_RH", compte.getStatutCompte());
        for (AffectationPosteEntity a : List.of(titulaire, interim)) {
            assertEquals(StatutAffectation.CLOTURE, a.getStatut());
            assertEquals(aujourdhui, a.getDateFin());
            assertEquals("SORTIE_RH", a.getMotifFin());
            verify(affectations).save(a);
        }
        assertEquals(0, daf.getEffectifActuel());
        assertEquals(0, dg.getEffectifActuel());
        // Le compte est désactivé, pas réattribué : aucune affectation nouvelle n'est créée.
        verify(affectations, times(2)).save(any());
    }
}
