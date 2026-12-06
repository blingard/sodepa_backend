package com.sodepa.erp.user;

import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.user.infrastructure.adapter.ComptesRacines;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * RG-HAB-007 : les comptes racines n'ont plus de permission propre. Ils
 * reçoivent le profil « Administration initiale », complété à chaque démarrage
 * de toute permission ajoutée au code, et attribué une seule fois.
 */
class ComptesRacinesTest {

    private final ProfilFonctionnelRepository profilRepo = mock(ProfilFonctionnelRepository.class);
    private final AffectationProfilUtilisateurRepository affRepo = mock(AffectationProfilUtilisateurRepository.class);
    private final ComptesRacines racines = new ComptesRacines(profilRepo, affRepo);
    private final UtilisateurEntity maker = ComptesRacines.nouveauCompte().id(UUID.randomUUID()).username("admin_maker").build();

    @Test
    @DisplayName("une racine est un compte hors employé")
    void natureHorsEmploye() {
        assertEquals(NatureCompte.HORS_EMPLOYE, maker.getNatureCompte());
        assertTrue(maker.estCompteRacine());
    }

    @Test
    @DisplayName("base vide : le profil est créé avec toutes les habilitations, puis attribué sans terme")
    void creeEtAttribue() {
        when(profilRepo.findByCodeIgnoreCase(ComptesRacines.CODE_PROFIL)).thenReturn(Optional.empty());
        when(profilRepo.save(any())).thenAnswer(inv -> {
            ProfilFonctionnelEntity p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });
        when(affRepo.findByUtilisateurIdAndActifTrue(maker.getId())).thenReturn(List.of());

        racines.preparer(maker);

        ArgumentCaptor<ProfilFonctionnelEntity> profil = ArgumentCaptor.forClass(ProfilFonctionnelEntity.class);
        verify(profilRepo).save(profil.capture());
        assertEquals(EnumSet.allOf(Permissions.class), profil.getValue().getPermissions());
        assertEquals("Administration initiale", profil.getValue().getLibelle());
        ArgumentCaptor<AffectationProfilUtilisateurEntity> attribution = ArgumentCaptor.forClass(AffectationProfilUtilisateurEntity.class);
        verify(affRepo).save(attribution.capture());
        assertEquals(maker.getId(), attribution.getValue().getUtilisateurId());
        assertNull(attribution.getValue().getDateFin());
    }

    @Test
    @DisplayName("base conservée : le profil existant est complété, l'attribution n'est pas dupliquée")
    void completeSansDupliquer() {
        ProfilFonctionnelEntity ancien = ProfilFonctionnelEntity.builder().id(UUID.randomUUID()).code(ComptesRacines.CODE_PROFIL)
                .libelle("Administration initiale").permissions(new HashSet<>(Set.of(Permissions.BUDGET_CLOTURE_EXERCICE))).actif(true).build();
        when(profilRepo.findByCodeIgnoreCase(ComptesRacines.CODE_PROFIL)).thenReturn(Optional.of(ancien));
        when(profilRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(affRepo.findByUtilisateurIdAndActifTrue(maker.getId())).thenReturn(List.of(AffectationProfilUtilisateurEntity.builder()
                .utilisateurId(maker.getId()).profil(ancien).dateDebut(LocalDate.now().minusDays(10)).actif(true).build()));

        racines.preparer(maker);

        assertEquals(EnumSet.allOf(Permissions.class), ancien.getPermissions());
        verify(affRepo, never()).save(any());
    }
}
