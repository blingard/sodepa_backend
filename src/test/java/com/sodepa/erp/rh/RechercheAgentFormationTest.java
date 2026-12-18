package com.sodepa.erp.rh;

import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.rh.presentation.responses.EmployeChoixResponse;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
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
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Choix de l'agent à inscrire en formation ({@code GET /api/rh/employes/choix/reclassement}) :
 * recherche sur matricule, nom et prénom, sans casse ni accents, au plus 50 ; sans
 * paramètre, la liste complète d'avant.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RechercheAgentFormationTest {

    @Mock
    private UtilsService utilsService;
    @Mock
    private EmployeRepository employes;
    @Mock
    private PostesOccupes postesOccupes;

    @InjectMocks
    private RhService rh;

    private final List<EmployeEntity> enFonction = new ArrayList<>();

    @BeforeEach
    void preparer() {
        enFonction.add(employe("NGOUNOU", "Hélène", "MAT-0101"));
        enFonction.add(employe("Ébénézer", "Paul", "MAT-0102"));
        enFonction.add(employe("Bello", "Amina", "RH-2024-0007"));
        IntStream.range(0, 60).forEach(i -> enFonction.add(employe("Agent" + i, "Test", String.format("LOT-%03d", i))));
        when(employes.findByStatutActivite(StatutActivite.EN_FONCTION)).thenReturn(enFonction);
        when(postesOccupes.postesActuels(any())).thenReturn(Map.of());
    }

    @Test
    @DisplayName("recherche sans casse ni accents sur nom, prénom, « prénom nom » et matricule")
    void rechercheNormalisee() {
        assertThat(noms(rh.employesAReclasser("helene", null))).containsExactly("Hélène NGOUNOU");
        assertThat(noms(rh.employesAReclasser("EBENEZER", null))).containsExactly("Paul Ébénézer");
        assertThat(noms(rh.employesAReclasser("  amina   bello ", null))).containsExactly("Amina Bello");
        assertThat(noms(rh.employesAReclasser("bello amina", null))).containsExactly("Amina Bello");
        assertThat(noms(rh.employesAReclasser("rh-2024", null))).containsExactly("Amina Bello");
        assertThat(rh.employesAReclasser("introuvable", null)).isEmpty();
        verify(utilsService, org.mockito.Mockito.atLeastOnce()).hasPermission(Permissions.MANAGE_FORMATION);
    }

    @Test
    @DisplayName("au plus 50 par défaut, limite bornée de 1 à 50 ; sans paramètre, la liste complète")
    void limite() {
        assertThat(rh.employesAReclasser("", null)).hasSize(RhService.LIMITE_CHOIX);
        assertThat(rh.employesAReclasser(null, 5)).hasSize(5);
        assertThat(rh.employesAReclasser("lot", 500)).hasSize(50);
        assertThat(rh.employesAReclasser("lot", 0)).hasSize(1);
        assertThat(rh.employesAReclasser()).hasSize(enFonction.size());
    }

    private static List<String> noms(List<EmployeChoixResponse> choix) {
        return choix.stream().map(EmployeChoixResponse::nomComplet).toList();
    }

    private static EmployeEntity employe(String nom, String prenom, String matricule) {
        EmployeEntity employe = new EmployeEntity();
        employe.setId(UUID.randomUUID());
        employe.setNom(nom);
        employe.setPrenom(prenom);
        employe.setMatricule(matricule);
        employe.setStatutActivite(StatutActivite.EN_FONCTION);
        return employe;
    }
}
