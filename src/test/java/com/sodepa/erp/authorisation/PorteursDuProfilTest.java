package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * #221 : le valideur d'une modification de profil voit combien de personnes
 * elle touche. Chacune est comptée une fois, à son premier titre ; une
 * affectation ou une délégation hors de sa fenêtre ne compte pas.
 */
class PorteursDuProfilTest {

    private final AffectationProfilUtilisateurRepository attributions = mock(AffectationProfilUtilisateurRepository.class);
    private final ProfilPosteRepository rattachements = mock(ProfilPosteRepository.class);
    private final AffectationPosteRepository affectations = mock(AffectationPosteRepository.class);
    private final DelegationPouvoirRepository delegations = mock(DelegationPouvoirRepository.class);

    private final IamGouvernanceService iam = new IamGouvernanceService(mock(ProfilFonctionnelRepository.class),
            attributions, mock(RegleSodRepository.class), mock(UserRepository.class), null, null,
            rattachements, mock(PosteRepository.class), affectations);

    private final UUID profilId = UUID.randomUUID();
    private final UUID posteA = UUID.randomUUID();
    private final UUID posteB = UUID.randomUUID();

    private static UtilisateurEntity compte() {
        return UtilisateurEntity.builder().id(UUID.randomUUID()).build();
    }

    private static AffectationPosteEntity occupe(UtilisateurEntity titulaire, LocalDate debut, LocalDate fin) {
        return AffectationPosteEntity.builder().employe(EmployeEntity.builder().id(UUID.randomUUID()).utilisateur(titulaire).build())
                .dateDebut(debut).dateFin(fin).statut(StatutAffectation.ACTIF).build();
    }

    private static DelegationPouvoirEntity delegation(UtilisateurEntity delegataire, Instant debut, Instant fin) {
        return DelegationPouvoirEntity.builder().delegataire(delegataire).dateDebut(debut).dateFin(fin)
                .statut(StatutDelegation.ACTIVE).build();
    }

    @Test
    void compteChacunUneFoisASonPremierTitre() {
        ReflectionTestUtils.setField(iam, "delegationPouvoirRepository", delegations);
        LocalDate aujourdhui = LocalDate.now();
        Instant maintenant = Instant.now();
        UtilisateurEntity consultant = compte();
        UtilisateurEntity titulaireA = compte();
        UtilisateurEntity titulaireDesDeux = compte();
        UtilisateurEntity partiHier = compte();
        UtilisateurEntity interimaire = compte();
        UtilisateurEntity ancienInterimaire = compte();

        when(attributions.findByProfilIdAndActifTrue(profilId)).thenReturn(List.of(
                AffectationProfilUtilisateurEntity.builder().utilisateurId(consultant.getId()).build()));
        when(rattachements.findByProfilId(profilId)).thenReturn(List.of(
                ProfilPosteEntity.builder().posteId(posteA).build(), ProfilPosteEntity.builder().posteId(posteB).build()));
        when(affectations.findByPosteIdAndStatut(posteA, StatutAffectation.ACTIF)).thenReturn(List.of(
                occupe(titulaireA, aujourdhui.minusYears(1), null),
                occupe(titulaireDesDeux, aujourdhui, aujourdhui),
                occupe(partiHier, aujourdhui.minusYears(1), aujourdhui.minusDays(1))));
        when(affectations.findByPosteIdAndStatut(posteB, StatutAffectation.ACTIF)).thenReturn(List.of(
                occupe(titulaireDesDeux, aujourdhui.minusMonths(1), null)));
        when(delegations.findByDelegantIdAndStatut(titulaireA.getId(), StatutDelegation.ACTIVE)).thenReturn(List.of(
                delegation(interimaire, maintenant.minus(Duration.ofDays(1)), maintenant.plus(Duration.ofDays(7))),
                delegation(ancienInterimaire, maintenant.minus(Duration.ofDays(30)), maintenant.minus(Duration.ofDays(1))),
                delegation(titulaireDesDeux, maintenant.minus(Duration.ofDays(1)), null)));

        assertEquals(new IamGouvernanceService.PorteursProfil(1, 2, 1), iam.porteursDuProfil(profilId));
    }

    @Test
    void profilACreerSansPorteur() {
        assertEquals(IamGouvernanceService.PorteursProfil.AUCUN, iam.porteursDuProfil(null));
    }
}
