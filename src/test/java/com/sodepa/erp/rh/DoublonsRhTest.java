package com.sodepa.erp.rh;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.organigramme.presentation.requests.AccorderDerogationRequest;
import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationDerogation;
import com.sodepa.erp.rh.infrastructure.adapter.regles.RegleCreationEmploye;
import com.sodepa.erp.rh.infrastructure.entities.GrilleSalarialeEntity;
import com.sodepa.erp.rh.infrastructure.entities.Sexe;
import com.sodepa.erp.rh.infrastructure.entities.TypeContrat;
import com.sodepa.erp.rh.infrastructure.repo.ContratTravailRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.rh.infrastructure.repo.GrilleSalarialeRepository;
import com.sodepa.erp.rh.presentation.requests.CreerEmployeRequest;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * Doublons des ressources humaines (lot 3) : employé (nom, prénom, date de
 * naissance, et CNPS s'il est saisi) et dérogation de permission. Le
 * recrutement ne force plus de circuit : il suit celui que la configuration
 * attache au type EMPLOYE, comme toute entité.
 */
class DoublonsRhTest {

    private static final LocalDate NAISSANCE = LocalDate.of(1990, 5, 4);

    private final EmployeRepository employes = mock(EmployeRepository.class);
    private final GrilleSalarialeRepository grilles = mock(GrilleSalarialeRepository.class);
    private final UniteOrganisationnelleRepository unites = mock(UniteOrganisationnelleRepository.class);
    private final UserRepository comptes = mock(UserRepository.class);
    private final DerogationPermissionRepository derogations = mock(DerogationPermissionRepository.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final MakerCheckerRequestJpaRepo demandes = mock(MakerCheckerRequestJpaRepo.class);
    private final WorkflowOperationEnAttenteRepository saisies = mock(WorkflowOperationEnAttenteRepository.class);

    private RhService rh;

    @BeforeEach
    void preparer() {
        rh = new RhService(employes, grilles, unites, mock(PostesOccupes.class), comptes, derogations,
                mock(AuditEventPublisher.class), utils, new ObjectMapper().findAndRegisterModules(),
                mock(ContratTravailRepository.class), workflow, mock(WorkflowStateService.class),
                new ControleCreation(demandes, saisies), new RegleCreationEmploye(() -> rh, employes),
                new RegleCreationDerogation(() -> rh, derogations));
        when(grilles.findByCategorieAndEchelon(8, "A")).thenReturn(Optional.of(GrilleSalarialeEntity.builder()
                .id(UUID.randomUUID()).categorie(8).echelon("A").salaireBase(new BigDecimal("250000")).build()));
        when(comptes.findByEmail(anyString())).thenReturn(Optional.empty());
        when(workflow.submitChange(any(), anyString(), anyMap(), any(), any(), any())).thenReturn(UUID.randomUUID());
    }

    // ─── Employé ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("EMPLOYE : même nom, prénom et date de naissance — 409 sans motif, motif transmis ; aucun circuit imposé")
    void employeDoublonProbable() {
        String identite = CleMetier.de("Mbarga", "Paul", NAISSANCE);
        when(employes.memeIdentite(identite, "")).thenReturn(ligne("SDP-2026-0001 — Paul Mbarga"));

        CreationContesteeException refus = conteste(() -> rh.creerEmploye(employe(null, null, null)));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_PROBABLE, refus.getCode());
        assertEquals("nom", refus.getVerification().constats().getFirst().champ());
        verify(workflow, never()).submitChange(any(), anyString(), anyMap(), any(), any(), any());

        rh.creerEmploye(employe(null, null, "Homonyme : autre personne, autre village"));
        // Le circuit est celui de la configuration (code préféré nul) : WF-RH-RECRUTEMENT n'est plus forcé.
        verify(workflow).submitChange(eq(MakerCheckerEntityName.EMPLOYE), anyString(),
                argThat(charge -> !charge.containsKey("motifDoublon") && !charge.containsKey("matricule")
                        && !charge.containsKey("numeroContrat")),
                eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat(d -> "Homonyme : autre personne, autre village".equals(d.motif()) && d.ressemblances().size() == 1));
        verify(workflow, never()).submitChange(any(), anyString(), anyMap(), any(), eq("WF-RH-RECRUTEMENT"), any());
        verify(workflow, never()).verifierEligibiliteMaker(any());
    }

    @Test
    @DisplayName("EMPLOYE : un CNPS saisi entre dans la clé ; sans ressemblance, la demande part sans motif")
    void employeAvecCnps() {
        rh.creerEmploye(employe(null, " cnps-0042 ", null));

        verify(employes).memeIdentite(CleMetier.de("Mbarga", "Paul", NAISSANCE), CleMetier.normaliser("CNPS-0042"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.EMPLOYE), anyString(), anyMap(),
                eq(MakerCheckerOperationType.CREATE), isNull(), argThat(d -> d.motif() == null && d.ressemblances().isEmpty()));
    }

    @Test
    @DisplayName("EMPLOYE : unité introuvable et e-mail déjà pris refusés sous leur champ (400) ; la vérification n'écrit rien")
    void employeRefusEtVerification() {
        UUID uniteInconnue = UUID.randomUUID();
        CreationContesteeException refus = conteste(() -> rh.creerEmploye(employe(uniteInconnue, null, null)));
        assertEquals(HttpStatus.BAD_REQUEST, refus.getStatus());
        assertEquals("UNITE_INTROUVABLE", refus.getCode());
        assertEquals("uniteOrganisationnelleId", refus.getVerification().constats().getFirst().champ());

        when(comptes.findByEmail(anyString())).thenReturn(Optional.of(UtilisateurEntity.builder().id(UUID.randomUUID()).build()));
        VerificationCreation verification = rh.verifierCreationEmploye(employe(uniteInconnue, null, null));
        assertEquals(List.of("email", "uniteOrganisationnelleId"),
                verification.constats().stream().map(Constat::champ).toList());
        assertEquals("EMAIL_DEJA_UTILISE", verification.constats().getFirst().code());
        verify(utils, times(2)).hasPermission(Permissions.CREATE_EMPLOYE);
        verifyNoInteractions(workflow);
        verify(employes, never()).save(any());
    }

    // ─── Dérogation ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("DEROGATION_PERMISSION : même permission en cours pour le même compte, probable ; bénéficiaire introuvable sous utilisateurId (400)")
    void derogation() {
        UtilisateurEntity beneficiaire = UtilisateurEntity.builder().id(UUID.randomUUID()).username("m.ewane").nom("Ewane")
                .prenom("Marie").natureCompte(NatureCompte.HORS_EMPLOYE).actif(true).build();
        when(comptes.findById(beneficiaire.getId())).thenReturn(Optional.of(beneficiaire));
        when(derogations.enCoursMemePermission(CleMetier.de(beneficiaire.getId(), Permissions.VIEW_ECRITURE.name())))
                .thenReturn(ligne("VIEW_ECRITURE jusqu'au 31/12/2026"));

        CreationContesteeException refus = conteste(() -> rh.accorderDerogation(derogation(beneficiaire.getId(), null)));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_PROBABLE, refus.getCode());
        assertEquals("permission", refus.getVerification().constats().getFirst().champ());
        verify(workflow, never()).submitChange(any(), anyString(), anyMap(), any(), any(), any());

        rh.accorderDerogation(derogation(beneficiaire.getId(), "Prolongation de l'intérim"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.DEROGATION_PERMISSION), anyString(),
                argThat(charge -> !charge.containsKey("motifDoublon")), eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat(d -> "Prolongation de l'intérim".equals(d.motif()) && d.ressemblances().size() == 1));

        CreationContesteeException inconnu = conteste(() -> rh.accorderDerogation(derogation(UUID.randomUUID(), null)));
        assertEquals(HttpStatus.BAD_REQUEST, inconnu.getStatus());
        assertEquals("BENEFICIAIRE_INTROUVABLE", inconnu.getCode());
        assertEquals("utilisateurId", inconnu.getVerification().constats().getFirst().champ());

        clearInvocations(workflow);
        assertEquals(Constat.DOUBLON_PROBABLE, rh.verifierCreationDerogation(derogation(beneficiaire.getId(), null))
                .constats().getFirst().code());
        verifyNoInteractions(workflow);
        verify(derogations, never()).save(any());
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    private static CreerEmployeRequest employe(UUID uniteId, String cnps, String motif) {
        return CreerEmployeRequest.builder().nom("MBARGA").prenom("paul").sexe(Sexe.values()[0]).dateNaissance(NAISSANCE)
                .email("paul.mbarga@sodepa.cm").telephone("+237690000001").numeroCnps(cnps)
                .typeContrat(TypeContrat.CDI).dateEmbauche(LocalDate.now()).uniteOrganisationnelleId(uniteId)
                .categorie(8).echelon("A").motifDoublon(motif).build();
    }

    private static AccorderDerogationRequest derogation(UUID compteId, String motif) {
        Instant debut = Instant.now();
        return AccorderDerogationRequest.builder().utilisateurId(compteId).permission(Permissions.VIEW_ECRITURE)
                .dateDebut(debut).dateFin(debut.plus(10, ChronoUnit.DAYS)).motif("Intérim").motifDoublon(motif).build();
    }

    private static List<Object[]> ligne(String libelle) {
        return List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), libelle});
    }

    private static CreationContesteeException conteste(Executable action) {
        return assertThrows(CreationContesteeException.class, action);
    }
}
