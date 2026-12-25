package com.sodepa.erp.rh;

import static org.mockito.Mockito.mock;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationEmploye;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.rh.infrastructure.repo.GrilleSalarialeRepository;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.BeforeEach;
import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.rh.presentation.requests.CreerEmployeRequest;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.application.WorkflowService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * RG-HAB-002 : un employé reçoit toujours un compte neuf. Un recrutement dont
 * l'e-mail appartient déjà à un compte est refusé dès la soumission : le
 * réutiliser ferait du compte d'un consultant celui d'un employé.
 */
@ExtendWith(MockitoExtension.class)
class RecrutementCompteNeufTest {

    @Mock
    private UtilsService utilsService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WorkflowService workflowService;

    @Mock
    private EmployeRepository employes;

    @Mock
    private MakerCheckerRequestJpaRepo demandes;

    @Mock
    private WorkflowOperationEnAttenteRepository saisies;

    private RhService rh;

    @BeforeEach
    void preparer() {
        rh = new RhService(employes, mock(GrilleSalarialeRepository.class), mock(UniteOrganisationnelleRepository.class),
                null, userRepository, null, null, utilsService, new ObjectMapper(), null, workflowService, null,
                new ControleCreation(demandes, saisies), new RegleCreationEmploye(() -> rh, employes), null);
    }

    private static CreerEmployeRequest recrutement(String email) {
        CreerEmployeRequest req = new CreerEmployeRequest();
        req.setNom("Mbarga");
        req.setPrenom("Paul");
        req.setEmail(email);
        req.setCategorie(8);
        req.setEchelon("A");
        return req;
    }

    @Test
    @DisplayName("e-mail déjà pris par un compte : refusé sous le champ email (400), aucune demande soumise")
    void emailDejaPris() {
        when(userRepository.findByEmail("p.mbarga@cabinet-x.cm")).thenReturn(Optional.of(UtilisateurEntity.builder()
                .id(UUID.randomUUID()).username("p.mbarga").natureCompte(NatureCompte.HORS_EMPLOYE).build()));

        CreationContesteeException refus = assertThrows(CreationContesteeException.class,
                () -> rh.creerEmploye(recrutement("P.Mbarga@cabinet-x.cm ")));

        assertEquals("EMAIL_DEJA_UTILISE", refus.getCode());
        assertEquals("email", refus.getVerification().constats().getFirst().champ());
        verifyNoInteractions(workflowService);
    }

    @Test
    @DisplayName("sans e-mail saisi, c'est l'adresse prénom.nom@sodepa.cm qui doit être libre")
    void emailParDefaut() {
        when(userRepository.findByEmail("paul.mbarga@sodepa.cm")).thenReturn(Optional.of(UtilisateurEntity.builder()
                .id(UUID.randomUUID()).username("paul.mbarga").natureCompte(NatureCompte.EMPLOYE).build()));

        assertEquals("EMAIL_DEJA_UTILISE",
                assertThrows(CreationContesteeException.class, () -> rh.creerEmploye(recrutement(null))).getCode());
        verifyNoInteractions(workflowService);
    }
}
