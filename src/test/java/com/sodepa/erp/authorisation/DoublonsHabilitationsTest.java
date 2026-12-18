package com.sodepa.erp.authorisation;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.application.ProfilsSousControle;
import com.sodepa.erp.authorisation.application.inputs.AttributionProfilInput;
import com.sodepa.erp.authorisation.application.inputs.RattachementProfilInput;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilCompte;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilFonctionnel;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationProfilPoste;
import com.sodepa.erp.authorisation.infrastructure.adapter.regles.RegleCreationRegleSod;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.AffectationProfilUtilisateurRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.authorisation.presentation.requests.DemandeProfilFonctionnelRequest;
import com.sodepa.erp.authorisation.presentation.requests.DemandeRegleSodRequest;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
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
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
 * Doublons et codes des habilitations (lot 3) : profil fonctionnel (libellé,
 * probable), règle SoD (mêmes éléments dans un ordre ou l'autre, probable),
 * rattachement d'un profil à un poste (certain : contrainte unique), et
 * attribution d'un profil à un compte (sans clé : refusée si déjà attribué).
 * Les codes PF- et RS- sont attribués à la validation.
 */
class DoublonsHabilitationsTest {

    private static final String ANNEE = String.valueOf(LocalDate.now().getYear());

    private final ProfilFonctionnelRepository profils = mock(ProfilFonctionnelRepository.class);
    private final RegleSodRepository regles = mock(RegleSodRepository.class);
    private final ProfilPosteRepository profilsDesPostes = mock(ProfilPosteRepository.class);
    private final PosteRepository postes = mock(PosteRepository.class);
    private final UserRepository comptes = mock(UserRepository.class);
    private final MakerCheckerRequestJpaRepo demandes = mock(MakerCheckerRequestJpaRepo.class);
    private final WorkflowService workflow = mock(WorkflowService.class);
    private final UtilsService utils = mock(UtilsService.class);

    private IamGouvernanceService iam;
    private ProfilsSousControle controle;

    @BeforeEach
    void preparer() {
        iam = new IamGouvernanceService(profils, mock(AffectationProfilUtilisateurRepository.class), regles, comptes,
                null, null, profilsDesPostes, postes, mock(AffectationPosteRepository.class));
        ReflectionTestUtils.setField(iam, "utilsService", utils);
        Clock horloge = Clock.fixed(Instant.parse("2026-12-07T09:00:00Z"), ZoneId.of("Africa/Douala"));
        controle = new ProfilsSousControle(iam, new CircuitReferentielBudgetaire(demandes, workflow, utils, comptes, horloge),
                demandes, comptes, postes, profils, regles, utils, horloge,
                new ControleCreation(demandes, mock(WorkflowOperationEnAttenteRepository.class)),
                new RegleCreationProfilCompte(iam), new RegleCreationProfilPoste(iam, profilsDesPostes),
                new RegleCreationProfilFonctionnel(iam, profils), new RegleCreationRegleSod(iam, regles));
        when(demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(anyString(), any(), any())).thenReturn(List.of());
        when(workflow.submitChange(any(), anyString(), anyMap(), any(), any(), any())).thenReturn(UUID.randomUUID());
    }

    // ─── Files d'attente du valideur ────────────────────────────────────────

    @Test
    @DisplayName("Files maker-checker : le doublon maintenu (motif, ressemblances) est montré au valideur, absent sinon")
    void doublonSignaleDansLesFilesDAttente() {
        when(utils.getCurrentUserData()).thenReturn(new com.sodepa.erp.share.UserData("checker", "Checker",
                UUID.randomUUID().toString(), Set.of(), null, Set.of(), "s", "j", UUID.randomUUID().toString(), Set.of()));
        java.util.Map<String, Object> ressemblance = java.util.Map.of("origine", "EXISTANT", "type", "PROFIL_FONCTIONNEL",
                "id", UUID.randomUUID().toString(), "libelle", "PF-2026-0001 — Audit externe");
        com.sodepa.erp.share.MakerCheckerRequestEntity signalee = com.sodepa.erp.share.MakerCheckerRequestEntity.builder()
                .id(UUID.randomUUID()).entityName(MakerCheckerEntityName.PROFIL_FONCTIONNEL)
                .status(com.sodepa.erp.utils.MakerCheckerStatus.PENDING).payload(java.util.Map.of("libelle", "Audit externe"))
                .motifDoublon("Mission distincte, autre périmètre").ressemblances(List.of(ressemblance)).build();
        com.sodepa.erp.share.MakerCheckerRequestEntity ordinaire = com.sodepa.erp.share.MakerCheckerRequestEntity.builder()
                .id(UUID.randomUUID()).entityName(MakerCheckerEntityName.PROFIL_FONCTIONNEL)
                .status(com.sodepa.erp.utils.MakerCheckerStatus.PENDING).payload(java.util.Map.of("libelle", "Paie")).build();
        when(demandes.findAllByEntityNameAndStatusAndMakerIdNot(any(), any(), anyString(), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(signalee, ordinaire),
                        org.springframework.data.domain.PageRequest.of(0, 20), 2));

        // Habilitations : profils fonctionnels, profils des comptes.
        var fonctionnels = controle.profilsFonctionnelsAValider(org.springframework.data.domain.PageRequest.of(0, 20)).content();
        assertEquals("Mission distincte, autre périmètre", fonctionnels.get(0).doublonSignale().motif());
        assertEquals(List.of(ressemblance), fonctionnels.get(0).doublonSignale().ressemblances());
        assertNull(fonctionnels.get(1).doublonSignale());
        var comptesEnAttente = controle.demandesAValider(MakerCheckerEntityName.PROFIL_COMPTE,
                org.springframework.data.domain.PageRequest.of(0, 20)).content();
        assertEquals("Mission distincte, autre périmètre", comptesEnAttente.get(0).doublonSignale().motif());
        assertNull(comptesEnAttente.get(1).doublonSignale());

        // Comptes et autres files génériques : la même forme, par le mapper commun.
        com.sodepa.erp.share.MakerCheckerMapper mapper = new com.sodepa.erp.share.MakerCheckerMapperImpl();
        assertEquals("Mission distincte, autre périmètre", mapper.toSmartDTO(signalee).doublonSignale().motif());
        assertEquals(1, mapper.toDTO(signalee).doublonSignale().ressemblances().size());
        assertNull(mapper.toSmartDTO(ordinaire).doublonSignale());
    }

    // ─── Profil fonctionnel ─────────────────────────────────────────────────

    @Test
    @DisplayName("PROFIL_FONCTIONNEL : même libellé — 409 sans motif, motif transmis ; la demande part sans code")
    void profilDoublonProbable() {
        when(profils.memeLibelle(CleMetier.de("Audit externe"))).thenReturn(ligne("PF-2026-0001 — Audit externe"));

        CreationContesteeException refus = conteste(() -> controle.demanderProfilFonctionnel(profil(" AUDIT  externe", null)));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_PROBABLE, refus.getCode());
        assertEquals("libelle", refus.getVerification().constats().getFirst().champ());
        rienSoumis();

        controle.demanderProfilFonctionnel(profil("Audit externe", "Mission distincte, autre périmètre"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.PROFIL_FONCTIONNEL), anyString(),
                argThat(charge -> charge.get("codeProfil") == null), eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat(d -> "Mission distincte, autre périmètre".equals(d.motif()) && d.ressemblances().size() == 1));
    }

    @Test
    @DisplayName("PROFIL_FONCTIONNEL : libellé vide refusé sous libelle (400) ; code inconnu refusé ; vérification sans écriture ; code PF-AAAA-NNNN")
    void profilRefusVerificationEtCode() {
        CreationContesteeException refus = conteste(() -> controle.demanderProfilFonctionnel(profil(" ", null)));
        assertEquals(HttpStatus.BAD_REQUEST, refus.getStatus());
        assertEquals("LIBELLE_PROFIL_OBLIGATOIRE", refus.getCode());
        assertEquals("libelle", refus.getVerification().constats().getFirst().champ());

        assertEquals("PROFIL_INCONNU", assertThrows(RequeteInvalideException.class, () -> controle.demanderProfilFonctionnel(
                new DemandeProfilFonctionnelRequest("PROFIL_FANTOME", "Fantôme", null, null, false, Set.of(), null))).getCode());

        when(profils.memeLibelle(CleMetier.de("Audit externe"))).thenReturn(ligne("PF-2026-0001 — Audit externe"));
        VerificationCreation verification = controle.verifierProfilFonctionnel(profil("Audit externe", null));
        assertEquals(Constat.DOUBLON_PROBABLE, verification.constats().getFirst().code());
        rienSoumis();
        verify(profils, never()).save(any());

        assertTrue(iam.codeDeNouveauProfil(null).matches("PF-" + ANNEE + "-\\d{4,}"));
        when(profils.existsByCodeIgnoreCase(argThat(c -> "PROFIL_ANCIEN".equalsIgnoreCase(c)))).thenReturn(true);
        assertTrue(iam.codeDeNouveauProfil("profil_ancien").matches("PF-" + ANNEE + "-\\d{4,}"),
                "un code saisi déjà pris n'est pas réutilisé");
    }

    // ─── Règle SoD ──────────────────────────────────────────────────────────

    @Test
    @DisplayName("REGLE_SOD : mêmes éléments dans l'autre ordre — 409 sans motif, motif transmis ; éléments identiques refusés sous elementB")
    void regleSod() {
        String cle = new RegleCreationRegleSod(iam, regles)
                .cle(regle("INIT_CREATE_TIERS", "VALIDATE_OR_REJECT_TIERS", null)).orElseThrow().valeur();
        when(regles.memesElements(cle)).thenReturn(ligne("RS-2026-0001 — Tiers"));

        CreationContesteeException refus = conteste(() -> controle.demanderRegleSod(
                regle("validate_or_reject_tiers", "init_create_tiers", null)));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_PROBABLE, refus.getCode());
        assertEquals("elementA", refus.getVerification().constats().getFirst().champ());
        rienSoumis();

        controle.demanderRegleSod(regle("VALIDATE_OR_REJECT_TIERS", "INIT_CREATE_TIERS", "Variante non bloquante pour l'audit"));
        verify(workflow).submitChange(eq(MakerCheckerEntityName.REGLE_SOD), anyString(),
                argThat(charge -> charge.get("codeProfil") == null), eq(MakerCheckerOperationType.CREATE), isNull(),
                argThat(d -> "Variante non bloquante pour l'audit".equals(d.motif()) && d.ressemblances().size() == 1));

        CreationContesteeException identiques = conteste(() -> controle.demanderRegleSod(
                regle("INIT_CREATE_TIERS", " init_create_tiers ", null)));
        assertEquals(HttpStatus.BAD_REQUEST, identiques.getStatus());
        assertEquals("ELEMENTS_REGLE_SOD_IDENTIQUES", identiques.getCode());
        assertEquals("elementB", identiques.getVerification().constats().getFirst().champ());

        assertTrue(iam.codeDeNouvelleRegleSod(null).matches("RS-" + ANNEE + "-\\d{4,}"));
    }

    // ─── Rattachement d'un profil à un poste ────────────────────────────────

    @Test
    @DisplayName("PROFIL_POSTE : profil déjà rattaché — doublon certain (409), sans motif possible ; poste introuvable sous posteId (400)")
    void rattachement() {
        PosteEntity poste = PosteEntity.builder().id(UUID.randomUUID()).codePoste("PST-2026-0001").intitule("Comptable").build();
        when(postes.findById(poste.getId())).thenReturn(Optional.of(poste));
        profil("PROFIL_AUDIT");
        when(profilsDesPostes.memeRattachement(CleMetier.de(poste.getId(), "PROFIL_AUDIT")))
                .thenReturn(ligne("PROFIL_AUDIT déjà rattaché au poste"));

        CreationContesteeException refus = conteste(() -> controle.demanderRattachement(poste.getId(), " profil_audit "));
        assertEquals(HttpStatus.CONFLICT, refus.getStatus());
        assertEquals(Constat.DOUBLON_CERTAIN, refus.getCode());
        assertEquals("codeProfil", refus.getVerification().constats().getFirst().champ());
        assertTrue(refus.getVerification().constats().getFirst().bloquant());
        rienSoumis();

        CreationContesteeException sansPoste = conteste(() -> controle.demanderRattachement(UUID.randomUUID(), "PROFIL_AUDIT"));
        assertEquals(HttpStatus.BAD_REQUEST, sansPoste.getStatus());
        assertEquals("POSTE_INTROUVABLE", sansPoste.getCode());
        assertEquals("posteId", sansPoste.getVerification().constats().getFirst().champ());

        VerificationCreation verification = controle.verifierRattachement(new RattachementProfilInput(poste.getId(), "PROFIL_AUDIT"));
        assertEquals(Constat.DOUBLON_CERTAIN, verification.constats().getFirst().code());
        rienSoumis();
        verify(profilsDesPostes, never()).save(any());
    }

    // ─── Attribution d'un profil à un compte ────────────────────────────────

    @Test
    @DisplayName("PROFIL_COMPTE : pas de clé de doublon ; compte et profil introuvables refusés sous leur champ (400), rien n'est écrit")
    void attribution() {
        assertTrue(new RegleCreationProfilCompte(iam).cle(new AttributionProfilInput(UUID.randomUUID(), "PROFIL_AUDIT",
                null, null, null, null)).isEmpty(), "le profil déjà attribué est un refus, pas une ressemblance");

        CreationContesteeException refus = conteste(() -> controle.demanderAttribution(UUID.randomUUID(), "PROFIL_FANTOME",
                null, null, null, null));
        assertEquals(HttpStatus.BAD_REQUEST, refus.getStatus());
        assertEquals("COMPTE_INTROUVABLE", refus.getCode());
        assertEquals(List.of("utilisateurId", "codeProfil"),
                refus.getVerification().constats().stream().map(Constat::champ).toList());
        assertEquals("PROFIL_INTROUVABLE", refus.getVerification().constats().get(1).code());

        VerificationCreation verification = controle.verifierAttribution(new AttributionProfilInput(UUID.randomUUID(),
                "PROFIL_FANTOME", null, null, null, null));
        assertEquals(2, verification.constats().size());
        rienSoumis();
        verify(utils, times(2)).hasPermission(Permissions.INIT_UPDATE_USER);
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    private void profil(String code) {
        when(profils.findByCodeIgnoreCase(argThat(c -> c != null && c.equalsIgnoreCase(code)))).thenReturn(Optional.of(ProfilFonctionnelEntity.builder()
                .id(UUID.randomUUID()).code(code).libelle(code).permissions(new HashSet<>(Set.of(Permissions.VIEW_ECRITURE)))
                .actif(true).build()));
    }

    private static DemandeProfilFonctionnelRequest profil(String libelle, String motif) {
        return new DemandeProfilFonctionnelRequest(null, libelle, null, null, false,
                Set.of(Permissions.GET_BUDGET_LIGNE_INFO), motif);
    }

    private static DemandeRegleSodRequest regle(String a, String b, String motif) {
        return new DemandeRegleSodRequest(null, "Tiers : création contre validation", null, a, b, "RG-REF-020", null,
                true, motif);
    }

    private static List<Object[]> ligne(String libelle) {
        return List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), libelle});
    }

    private static CreationContesteeException conteste(Executable action) {
        return assertThrows(CreationContesteeException.class, action);
    }

    private void rienSoumis() {
        verify(workflow, never()).submitChange(any(), anyString(), anyMap(), any(), any(), any());
        verify(workflow, never()).submitChange(any(), anyString(), anyMap(), any());
    }
}
