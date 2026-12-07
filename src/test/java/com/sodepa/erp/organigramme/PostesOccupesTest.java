package com.sodepa.erp.organigramme;

import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * RG-HAB-004 : le poste d'un employé est celui de son affectation active.
 * Plusieurs affectations actives : la titulaire l'emporte, sinon la plus
 * récente ; une affectation à venir ou échue ne compte pas.
 */
class PostesOccupesTest {

    private static final LocalDate AUJOURDHUI = LocalDate.now(ZoneId.of("Africa/Douala"));

    private final AffectationPosteRepository affectations = mock(AffectationPosteRepository.class);
    private final PostesOccupes postes = new PostesOccupes(affectations);

    private final EmployeEntity paul = EmployeEntity.builder().id(UUID.randomUUID()).matricule("SOD-0101").build();
    private final EmployeEntity awa = EmployeEntity.builder().id(UUID.randomUUID()).matricule("SOD-0102").build();
    private final PosteEntity daf = poste("POSTE_DAF");
    private final PosteEntity dg = poste("POSTE_DG");
    private final PosteEntity comptable = poste("POSTE_COMPTABLE");

    private static PosteEntity poste(String code) {
        return PosteEntity.builder().id(UUID.randomUUID()).codePoste(code).intitule(code).build();
    }

    private static AffectationPosteEntity affectation(EmployeEntity employe, PosteEntity poste, TypeAffectation type,
                                                      LocalDate debut, LocalDate fin) {
        return AffectationPosteEntity.builder().id(UUID.randomUUID()).employe(employe).poste(poste).typeAffectation(type)
                .dateDebut(debut).dateFin(fin).statut(StatutAffectation.ACTIF).build();
    }

    @Test
    @DisplayName("sans affectation active, l'employé n'occupe aucun poste (recrutement sans poste)")
    void aucunPoste() {
        when(affectations.findByEmployeIdAndStatut(paul.getId(), StatutAffectation.ACTIF)).thenReturn(List.of());

        assertEquals(Optional.empty(), postes.posteActuel(paul.getId()));
        assertEquals(Optional.empty(), postes.posteActuel(null));
        assertEquals(Map.of(), postes.postesActuels(List.of()));
        verify(affectations, never()).findByEmployeIdInAndStatut(any(), any());
    }

    @Test
    @DisplayName("la titulaire l'emporte sur un intérim plus récent ; l'à-venir et l'échu sont ignorés")
    void titulaireDAbord() {
        when(affectations.findByEmployeIdAndStatut(paul.getId(), StatutAffectation.ACTIF)).thenReturn(List.of(
                affectation(paul, dg, TypeAffectation.INTERIMAIRE, AUJOURDHUI.minusDays(2), null),
                affectation(paul, daf, TypeAffectation.TITULAIRE, AUJOURDHUI.minusYears(2), null),
                affectation(paul, comptable, TypeAffectation.TITULAIRE, AUJOURDHUI.plusDays(5), null),
                affectation(paul, comptable, TypeAffectation.TITULAIRE, AUJOURDHUI.minusYears(5), AUJOURDHUI.minusDays(1))));

        assertEquals(daf, postes.posteActuel(paul.getId()).orElseThrow());
    }

    @Test
    @DisplayName("sans titulaire, l'affectation la plus récente donne le poste")
    void plusRecenteSansTitulaire() {
        when(affectations.findByEmployeIdAndStatut(paul.getId(), StatutAffectation.ACTIF)).thenReturn(List.of(
                affectation(paul, comptable, TypeAffectation.INTERIMAIRE, AUJOURDHUI.minusMonths(3), null),
                affectation(paul, dg, TypeAffectation.INTERIMAIRE, AUJOURDHUI, AUJOURDHUI)));

        assertEquals(dg, postes.posteActuel(paul.getId()).orElseThrow());
    }

    @Test
    @DisplayName("en lot : un poste par employé affecté, rien pour celui dont l'affectation n'a pas commencé")
    void enLot() {
        when(affectations.findByEmployeIdInAndStatut(List.of(paul.getId(), awa.getId()), StatutAffectation.ACTIF))
                .thenReturn(List.of(
                        affectation(paul, daf, TypeAffectation.TITULAIRE, AUJOURDHUI.minusYears(1), null),
                        affectation(paul, dg, TypeAffectation.INTERIMAIRE, AUJOURDHUI.minusDays(1), null),
                        affectation(awa, comptable, TypeAffectation.TITULAIRE, AUJOURDHUI.plusMonths(1), null)));

        assertEquals(Map.of(paul.getId(), daf), postes.postesActuels(List.of(paul.getId(), awa.getId())));
    }

    @Test
    @DisplayName("les occupants d'un poste : le titulaire d'abord, chacun une seule fois")
    void occupants() {
        when(affectations.findByPosteIdAndStatut(dg.getId(), StatutAffectation.ACTIF)).thenReturn(List.of(
                affectation(awa, dg, TypeAffectation.INTERIMAIRE, AUJOURDHUI.minusDays(3), null),
                affectation(paul, dg, TypeAffectation.TITULAIRE, AUJOURDHUI.minusYears(1), null),
                affectation(awa, dg, TypeAffectation.INTERIMAIRE, AUJOURDHUI.minusDays(10), null)));

        assertEquals(List.of(paul, awa), postes.titulaires(dg.getId()));
        assertEquals(List.of(), postes.titulaires(null));
    }
}
