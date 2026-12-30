package com.sodepa.erp.organigramme;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.organigramme.application.inputs.AffecterCollaborateurInput;
import com.sodepa.erp.organigramme.application.inputs.CreerDelegationInput;
import com.sodepa.erp.organigramme.application.inputs.CreerPosteInput;
import com.sodepa.erp.organigramme.application.inputs.CreerUniteInput;
import com.sodepa.erp.organigramme.infrastructure.adapter.OrganigrammeAdapter;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationAffectation;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationDelegation;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationPoste;
import com.sodepa.erp.organigramme.infrastructure.adapter.regles.RegleCreationUnite;
import com.sodepa.erp.organigramme.infrastructure.entities.CategorieConvention;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.ObjectifUniteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.OrganigrammeVersionRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.TypeStructureRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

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
 * Doublons et codes de l'organigramme (lot 3) : unité, poste, affectation,
 * délégation. Une ressemblance demande un motif (409 sans lui), le motif part
 * avec la demande ; une référence absente est refusée sous son champ (400) ;
 * la vérification n'écrit rien ; les codes d'unité et de poste sont attribués
 * à la création réelle.
 */
class DoublonsOrganigrammeTest {

    private static final String ANNEE = String.valueOf(LocalDate.now().getYear());

    private final UniteOrganisationnelleRepository unites = mock(UniteOrganisationnelleRepository.class);
    private final PosteRepository postes = mock(PosteRepository.class);
    private final AffectationPosteRepository affectations = mock(AffectationPosteRepository.class);
    private final DelegationPouvoirRepository delegations = mock(DelegationPouvoirRepository.class);
    private final UserRepository comptes = mock(UserRepository.class);
    private final EmployeRepository employes = mock(EmployeRepository.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final UtilsService utils = mock(UtilsService.class);
    private final MakerCheckerRequestJpaRepo demandes = mock(MakerCheckerRequestJpaRepo.class);
    private final WorkflowOperationEnAttenteRepository saisies = mock(WorkflowOperationEnAttenteRepository.class);

    private OrganigrammeAdapter adapter;

    @BeforeEach
    void preparer() {
        adapter = new OrganigrammeAdapter(unites, postes, affectations, mock(OrganigrammeVersionRepository.class),
                delegations, comptes, mock(TypeStructureRepository.class), mock(ObjectifUniteRepository.class), employes,
                workflow, utils, new ObjectMapper().findAndRegisterModules(), mock(AuditEventPublisher.class),
                new ControleCreation(demandes, saisies), new GenerateurDeCodes(null),
                new RegleCreationUnite(() -> adapter, unites), new RegleCreationPoste(() -> adapter, postes),
                new RegleCreationAffectation(() -> adapter, affectations),
                new RegleCreationDelegation(() -> adapter, delegations));
        when(workflow.submitChange(any(), anyString(), anyMap(), any(), any(), any())).thenReturn(UUID.randomUUID());
    }

    // ─── Unité ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("UNITE : même intitulé sous le même parent — doublon probable, 409 sans motif, motif transmis avec la demande")
    void uniteDoublonProbable() {
        UniteOrganisationnelleEntity dg = unite("/UO-2026-0001/");
        when(unites.memeIntituleSousLeMemeParent(CleMetier.de(dg.getId(), "Service des études")))
                .thenReturn(ligne("UO-2026-0002 — Service des Études"));

        CreationContesteeException refus = conteste(() -> adapter.creerUnite(unite("Service des ETUDES", dg.getId(), null)));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_PROBABLE, refus.getCode());
        assertEquals("intitule", premier(refus).champ());
        rienSoumis();

        adapter.creerUnite(unite("Service des études", dg.getId(), "Deux services distincts, un par site"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.UNITE_ORGANISATIONNELLE), anyString(),
                argThat(charge -> !charge.containsKey("code") && !charge.containsKey("motifDoublon")),
                eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat(motive("Deux services distincts, un par site", 1)));
    }

    @Test
    @DisplayName("UNITE : parent introuvable refusé sous parentId (400) ; la vérification n'écrit rien ; code UO-AAAA-NNNN à la création")
    void uniteReferenceVerificationEtCode() {
        UUID inconnu = UUID.randomUUID();
        CreationContesteeException refus = conteste(() -> adapter.creerUnite(unite("Cellule", inconnu, null)));
        assertEquals(HttpStatus.BAD_REQUEST, refus.getStatus());
        assertEquals("UNITE_PARENTE_INTROUVABLE", refus.getCode());
        assertEquals("parentId", premier(refus).champ());

        VerificationCreation verification = adapter.verifierCreationUnite(unite("Cellule", inconnu, null));
        assertEquals(List.of("parentId"), verification.constats().stream().map(Constat::champ).toList());
        verify(utils, times(2)).hasPermission(Permissions.CREATE_UNITE);
        rienSoumis();
        verify(unites, never()).save(any());

        when(unites.save(any())).thenAnswer(inv -> inv.getArgument(0));
        adapter.creerUniteDepuisCircuit(unite("Cellule", null, null));
        UniteOrganisationnelleEntity creee = enregistree(unites, UniteOrganisationnelleEntity.class);
        assertTrue(creee.getCode().matches("UO-" + ANNEE + "-\\d{4,}"), creee.getCode());
        assertEquals("/" + creee.getCode() + "/", creee.getMaterializedPath());
    }

    // ─── Poste ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("POSTE : même intitulé dans l'unité, probable ; unité introuvable sous uniteOrganisationnelleId ; code PST-AAAA-NNNN à la création")
    void poste() {
        UniteOrganisationnelleEntity unite = unite("/UO-2026-0001/");
        when(postes.memeIntituleDansLUnite(CleMetier.de(unite.getId(), "Chef de bureau")))
                .thenReturn(ligne("PST-2026-0001 — Chef de bureau"));
        CreerPosteInput saisie = CreerPosteInput.builder().intitule("Chef de bureau").uniteOrganisationnelleId(unite.getId())
                .categorieConvention(CategorieConvention.values()[0]).build();

        CreationContesteeException refus = conteste(() -> adapter.creerPoste(saisie));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_PROBABLE, refus.getCode());
        assertEquals("intitule", premier(refus).champ());
        assertEquals(Constat.DOUBLON_PROBABLE, adapter.verifierCreationPoste(saisie).constats().getFirst().code());
        rienSoumis();

        CreationContesteeException sansUnite = conteste(() -> adapter.creerPoste(CreerPosteInput.builder()
                .intitule("Comptable").uniteOrganisationnelleId(UUID.randomUUID()).build()));
        assertEquals(HttpStatus.BAD_REQUEST, sansUnite.getStatus());
        assertEquals("UNITE_INTROUVABLE", sansUnite.getCode());
        assertEquals("uniteOrganisationnelleId", premier(sansUnite).champ());

        adapter.creerPoste(CreerPosteInput.builder().intitule("Chef de bureau").uniteOrganisationnelleId(unite.getId())
                .categorieConvention(CategorieConvention.values()[0]).motifDoublon("Second bureau ouvert").build());
        verify(workflow).submitChange(eq(MakerCheckerEntityName.POSTE), anyString(),
                argThat(charge -> !charge.containsKey("codePoste") && !charge.containsKey("motifDoublon")),
                eq(MakerCheckerOperationType.CREATE), isNull(), argThat(motive("Second bureau ouvert", 1)));

        // À la création réelle, la ressemblance a été tranchée : seul le code reste à attribuer.
        when(postes.save(any())).thenAnswer(inv -> inv.getArgument(0));
        adapter.creerPosteDepuisCircuit(saisie);
        PosteEntity cree = enregistree(postes, PosteEntity.class);
        assertTrue(cree.getCodePoste().matches("PST-" + ANNEE + "-\\d{4,}"), cree.getCodePoste());
    }

    // ─── Affectation ────────────────────────────────────────────────────────

    @Test
    @DisplayName("AFFECTATION_POSTE : même employé sur le même poste, probable ; employé introuvable sous employeId (400)")
    void affectation() {
        EmployeEntity employe = EmployeEntity.builder().id(UUID.randomUUID()).matricule("SDP-2026-0001").nom("Bello")
                .prenom("Awa").statutActivite(StatutActivite.EN_FONCTION).build();
        when(employes.findById(employe.getId())).thenReturn(Optional.of(employe));
        PosteEntity poste = PosteEntity.builder().id(UUID.randomUUID()).codePoste("PST-2026-0001").intitule("Comptable")
                .uniteOrganisationnelle(unite("/UO-2026-0001/")).effectifAutorise(3).effectifActuel(1).build();
        when(postes.findById(poste.getId())).thenReturn(Optional.of(poste));
        when(affectations.enCoursSurLeMemePoste(CleMetier.de(employe.getId(), poste.getId())))
                .thenReturn(ligne("SDP-2026-0001 — PST-2026-0001, depuis le 05/01/2026"));

        CreationContesteeException refus = conteste(() -> adapter.affecterCollaborateur(affectation(employe.getId(), poste.getId(), null)));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_PROBABLE, refus.getCode());
        assertEquals("posteId", premier(refus).champ());
        rienSoumis();

        adapter.affecterCollaborateur(affectation(employe.getId(), poste.getId(), "Intérim en plus du poste occupé"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.AFFECTATION_POSTE), anyString(),
                argThat(charge -> !charge.containsKey("motifDoublon")), eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat(motive("Intérim en plus du poste occupé", 1)));

        CreationContesteeException sansEmploye = conteste(() -> adapter.affecterCollaborateur(
                affectation(UUID.randomUUID(), poste.getId(), null)));
        assertEquals(HttpStatus.BAD_REQUEST, sansEmploye.getStatus());
        assertEquals("EMPLOYE_INTROUVABLE", sansEmploye.getCode());
        assertEquals("employeId", premier(sansEmploye).champ());

        clearInvocations(workflow, affectations);
        assertEquals(Constat.DOUBLON_PROBABLE, adapter.verifierCreationAffectation(
                affectation(employe.getId(), poste.getId(), null)).constats().getFirst().code());
        rienSoumis();
        verify(affectations, never()).save(any());
    }

    // ─── Délégation ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("DELEGATION_SIGNATURE : même délégant et même délégataire en cours, probable ; délégataire introuvable sous delegataireId (400)")
    void delegation() {
        UtilisateurEntity delegant = compteEmploye("dg.sodepa");
        UtilisateurEntity delegataire = compteEmploye("daf.sodepa");
        when(delegations.enCoursEntreLesMemesComptes(CleMetier.de(delegant.getId(), delegataire.getId())))
                .thenReturn(ligne("Délégation active jusqu'au 31/12/2026"));

        CreationContesteeException refus = conteste(() -> adapter.creerDelegation(delegation(delegant.getId(), delegataire.getId(), null)));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_PROBABLE, refus.getCode());
        assertEquals("delegataireId", premier(refus).champ());
        rienSoumis();

        adapter.creerDelegation(delegation(delegant.getId(), delegataire.getId(), "Prolongation pendant la mission"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.DELEGATION_SIGNATURE), anyString(),
                argThat(charge -> !charge.containsKey("motifDoublon")), eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat(motive("Prolongation pendant la mission", 1)));

        CreationContesteeException inconnu = conteste(() -> adapter.creerDelegation(
                delegation(delegant.getId(), UUID.randomUUID(), null)));
        assertEquals(HttpStatus.BAD_REQUEST, inconnu.getStatus());
        assertEquals("COMPTE_INTROUVABLE", inconnu.getCode());
        assertEquals("delegataireId", premier(inconnu).champ());
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    private UniteOrganisationnelleEntity unite(String chemin) {
        UniteOrganisationnelleEntity unite = UniteOrganisationnelleEntity.builder().id(UUID.randomUUID())
                .code(chemin.replace("/", "")).intitule("Direction").materializedPath(chemin).build();
        when(unites.findById(unite.getId())).thenReturn(Optional.of(unite));
        return unite;
    }

    private static CreerUniteInput unite(String intitule, UUID parentId, String motif) {
        return CreerUniteInput.builder().intitule(intitule).typeUnite(TypeUniteOrganisationnelle.values()[0])
                .parentId(parentId).motifDoublon(motif).build();
    }

    private static AffecterCollaborateurInput affectation(UUID employeId, UUID posteId, String motif) {
        return AffecterCollaborateurInput.builder().employeId(employeId).posteId(posteId)
                .typeAffectation(TypeAffectation.INTERIMAIRE).dateDebut(LocalDate.now()).motifDoublon(motif).build();
    }

    private UtilisateurEntity compteEmploye(String identifiant) {
        UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID()).username(identifiant).nom("Nom")
                .prenom("Prénom").natureCompte(NatureCompte.EMPLOYE).actif(true).build();
        when(comptes.findById(compte.getId())).thenReturn(Optional.of(compte));
        return compte;
    }

    private static CreerDelegationInput delegation(UUID delegant, UUID delegataire, String motif) {
        Instant debut = Instant.now();
        return CreerDelegationInput.builder().delegantId(delegant).delegataireId(delegataire)
                .typeDelegation(TypeDelegation.TOTALE).dateDebut(debut).dateFin(debut.plus(10, ChronoUnit.DAYS))
                .motifDoublon(motif).build();
    }

    private static List<Object[]> ligne(String libelle) {
        return List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), libelle});
    }

    private static CreationContesteeException conteste(Executable action) {
        return assertThrows(CreationContesteeException.class, action);
    }

    private static Constat premier(CreationContesteeException refus) {
        return refus.getVerification().constats().getFirst();
    }

    private static org.mockito.ArgumentMatcher<SignalementDoublon> motive(String motif, int ressemblances) {
        return d -> d != null && motif.equals(d.motif()) && d.ressemblances().size() == ressemblances && d.cle() != null;
    }

    private void rienSoumis() {
        verify(workflow, never()).submitChange(any(), anyString(), anyMap(), any(), any(), any());
        verify(workflow, never()).submitChange(any(), anyString(), anyMap(), any());
    }

    private static <E> E enregistree(org.springframework.data.repository.CrudRepository<E, UUID> depot, Class<E> type) {
        ArgumentCaptor<E> capture = ArgumentCaptor.forClass(type);
        verify(depot, atLeastOnce()).save(capture.capture());
        return capture.getValue();
    }
}
