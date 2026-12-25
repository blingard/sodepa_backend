package com.sodepa.erp.formation;

import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.formation.application.EligibiliteReclassement;
import com.sodepa.erp.formation.application.FormationService;
import com.sodepa.erp.formation.infrastructure.adapter.regles.ReglesCreationActivitesFormation;
import com.sodepa.erp.formation.infrastructure.repo.FormationReclassementRepository;
import com.sodepa.erp.formation.presentation.requests.ProposerReclassementRequest;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.RegleSimple;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

/**
 * Reclassement : l'éligibilité (ancienneté ≥ 5 ans, formation ≥ 18 mois)
 * se contrôle dès la vérification et la soumission, par des constats
 * bloquants traduisibles, et de nouveau à l'exécution du circuit.
 */
class EligibiliteReclassementTest {

    private final UUID agent = UUID.randomUUID();
    private JdbcTemplate jdbc;
    private ParametreConfigurationService parametres;
    private EligibiliteReclassement eligibilite;
    private RegleSimple<ProposerReclassementRequest> regle;
    private ControleCreation controle;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparer() {
        jdbc = mock(JdbcTemplate.class);
        parametres = mock(ParametreConfigurationService.class);
        when(parametres.getInt(anyString(), org.mockito.ArgumentMatchers.anyInt()))
                .thenAnswer(i -> i.getArgument(1));
        ObjectProvider<ParametreConfigurationService> fournisseur = mock(ObjectProvider.class);
        when(fournisseur.getIfAvailable()).thenReturn(parametres);
        eligibilite = new EligibiliteReclassement(fournisseur);
        regle = new ReglesCreationActivitesFormation(jdbc, eligibilite).regleCreationReclassement();
        // L'échelon visé existe dans la grille.
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), any(), any())).thenReturn(true);
        controle = new ControleCreation(mock(MakerCheckerRequestJpaRepo.class), mock(WorkflowOperationEnAttenteRepository.class));
    }

    private void embaucheIlYA(int annees) {
        when(jdbc.queryForList(anyString(), eq(LocalDate.class), any()))
                .thenReturn(List.of(LocalDate.now().minusYears(annees).minusDays(1)));
    }

    private ProposerReclassementRequest demande(int mois) {
        return ProposerReclassementRequest.builder().employeId(agent).intituleDiplomeFormation("Licence pro")
                .dureeFormationMois(mois).nouvelleCategorie(7).nouvelEchelon("B").build();
    }

    @Test
    @DisplayName("vérification : ancienneté et durée insuffisantes, deux constats bloquants sous leur champ")
    void verificationReleveLesDeuxRefus() {
        embaucheIlYA(2);
        VerificationCreation v = controle.verifier(regle, demande(12));
        assertThat(v.refusee()).isTrue();
        assertThat(v.constats()).extracting(Constat::champ, Constat::code, Constat::bloquant).containsExactly(
                org.assertj.core.groups.Tuple.tuple("employeId", EligibiliteReclassement.ANCIENNETE_INSUFFISANTE, true),
                org.assertj.core.groups.Tuple.tuple("dureeFormationMois", EligibiliteReclassement.DUREE_INSUFFISANTE, true));
        assertThat(v.constats().getFirst().message()).contains("2 ans").contains("5 ans");
        assertThat(v.constats().get(1).message()).contains("12 mois").contains("18 mois");
    }

    @Test
    @DisplayName("soumission : refusée en 400 avec le code d'éligibilité, avant tout circuit")
    void soumissionRefusee() {
        embaucheIlYA(3);
        assertThatThrownBy(() -> controle.exiger(regle, demande(24), null))
                .isInstanceOfSatisfying(CreationContesteeException.class, e -> {
                    assertThat(e.getCode()).isEqualTo(EligibiliteReclassement.ANCIENNETE_INSUFFISANTE);
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
    }

    @Test
    @DisplayName("seuils paramétrés : lus dans la configuration")
    void seuilsParametres() {
        when(parametres.getInt(eq("formation.anciennete_min_reclassement_annees"), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(2);
        when(parametres.getInt(eq("formation.duree_min_formation_reclassement_mois"), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(6);
        embaucheIlYA(3);
        assertThat(controle.verifier(regle, demande(12)).constats()).isEmpty();
    }

    @Test
    @DisplayName("agent éligible : aucun constat d'éligibilité")
    void agentEligible() {
        embaucheIlYA(10);
        assertThat(controle.verifier(regle, demande(24)).constats()).isEmpty();
    }

    @Test
    @DisplayName("agent inconnu : seul le refus EMPLOYE_INTROUVABLE, sans calcul d'ancienneté")
    void agentInconnu() {
        when(jdbc.queryForList(anyString(), eq(LocalDate.class), any())).thenReturn(List.of());
        assertThat(controle.verifier(regle, demande(24)).constats()).extracting(Constat::code)
                .containsExactly("EMPLOYE_INTROUVABLE");
    }

    @Test
    @DisplayName("exécution du circuit : le service refuse toujours un agent devenu non éligible")
    void executionControleEncore() {
        UtilsService utils = mock(UtilsService.class);
        EmployeRepository employes = mock(EmployeRepository.class);
        FormationReclassementRepository reclassements = mock(FormationReclassementRepository.class);
        FormationService service = new FormationService(null, null, null, null, reclassements, employes, null,
                parametres, eligibilite, utils);
        when(employes.findById(agent)).thenReturn(Optional.of(EmployeEntity.builder().id(agent)
                .dateEmbauche(LocalDate.now().minusYears(1)).build()));
        assertThatThrownBy(() -> service.proposerReclassement(demande(24)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1 ans d'ancienneté");
        verify(reclassements, never()).save(any());
    }
}
