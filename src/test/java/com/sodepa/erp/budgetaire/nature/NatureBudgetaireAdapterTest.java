package com.sodepa.erp.budgetaire.nature;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.UsageReferentiels;
import com.sodepa.erp.budgetaire.nature.application.inputs.CreerNatureInput;
import com.sodepa.erp.budgetaire.nature.application.inputs.ModifierNatureInput;
import com.sodepa.erp.budgetaire.nature.application.outputs.NatureBudgetaireOutput;
import com.sodepa.erp.budgetaire.nature.infrastructure.adapter.NatureBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nature.infrastructure.adapter.regles.RegleCreationNature;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.RegleCompteNature;
import com.sodepa.erp.budgetaire.nature.infrastructure.event.DemandeNatureEvent;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire.FONCTIONNEMENT;
import static com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire.INVESTISSEMENT;
import static com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire.PRODUITS;
import static com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire.DEPENSE;
import static com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire.RECETTE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Règles de US-BUD-108 pour les natures : compte existant au plan comptable,
 * cohérence section, sens et classe de compte, cycle de vie maker-checker.
 */
@ExtendWith(MockitoExtension.class)
class NatureBudgetaireAdapterTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-11-23T09:00:00Z"), ZoneId.of("Africa/Douala"));
    private static final String CHEF_BUDGET = "11111111-1111-1111-1111-111111111111";
    private static final String VALIDATEUR = "22222222-2222-2222-2222-222222222222";

    @Mock private NatureBudgetaireRepository natureRepository;
    @Mock private CompteRepository compteRepository;
    @Mock private MakerCheckerRequestJpaRepo demandeRepository;
    @Mock private WorkflowService workflowService;
    @Mock private UtilsService utilsService;
    @Mock private UserRepository utilisateurRepository;
    @Mock private UsageReferentiels usageReferentiels;
    @Mock private WorkflowOperationEnAttenteRepository saisies;
    @Mock private GenerateurDeCodes codes;

    private NatureBudgetaireAdapter adapter;
    private CompteEntity ventes;
    private CompteEntity achats;

    @BeforeEach
    void preparer() {
        adapter = new NatureBudgetaireAdapter(natureRepository, compteRepository,
                new CircuitReferentielBudgetaire(demandeRepository, workflowService, utilsService, utilisateurRepository, HORLOGE),
                utilsService, usageReferentiels, HORLOGE, new ControleCreation(demandeRepository, saisies),
                new RegleCreationNature(() -> adapter, natureRepository), codes);
        ventes = compte("701", "Ventes de marchandises");
        achats = compte("601", "Achats de marchandises");
        lenient().when(compteRepository.findByCode(anyString())).thenReturn(Optional.empty());
        lenient().when(compteRepository.findByCode("701")).thenReturn(Optional.of(ventes));
        lenient().when(compteRepository.findByCode("601")).thenReturn(Optional.of(achats));
        lenient().when(compteRepository.findById(ventes.getId())).thenReturn(Optional.of(ventes));
        lenient().when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(anyString(), any(), any()))
                .thenReturn(List.of());
    }

    /** Identifiant d'une nature du jeu d'essai, stable d'un appel à l'autre. */
    private static UUID id(String code) {
        return UUID.nameUUIDFromBytes(("nature-" + code).getBytes());
    }

    private static CompteEntity compte(String code, String intitule) {
        return CompteEntity.builder().id(UUID.nameUUIDFromBytes(code.getBytes())).code(code).intitule(intitule)
                .isAuxiliaire(false).build();
    }

    private NatureBudgetaireEntity nature(String code, boolean actif) {
        return NatureBudgetaireEntity.builder().id(id(code)).code(code)
                .libelle("Ventes de bovins").section(PRODUITS).sens(RECETTE).compteId(ventes.getId()).actif(actif)
                .creePar(CHEF_BUDGET).creeLe(HORLOGE.instant()).validePar(VALIDATEUR).valideLe(HORLOGE.instant())
                .version(0L).build();
    }

    private void connecte(String userId) {
        when(utilsService.getCurrentUserData()).thenReturn(new UserData(
                "u", "Utilisateur", userId, Set.of(), "u@sodepa.cm", Set.of(), "s", "jwt", "iam",
                Set.of(), false));
    }

    private static MakerCheckerRequestEntity demande(UUID natureId, DemandeNatureEvent charge) {
        return MakerCheckerRequestEntity.builder()
                .id(UUID.randomUUID()).entityName(MakerCheckerEntityName.BUDGET_NATURE).entityPk(natureId.toString())
                .makerId(CHEF_BUDGET).status(MakerCheckerStatus.PENDING).payload(charge.versCharge())
                .checkerOperationType(charge.operation().typeMakerChecker())
                .createdAt(HORLOGE.instant().minus(1, ChronoUnit.HOURS))
                .expiredAt(HORLOGE.instant().plus(10, ChronoUnit.DAYS)).build();
    }

    private static void assertCode(String code, ApiException e) {
        assertEquals(code, e.getCode());
    }

    @Nested
    @DisplayName("Demande de création")
    class Creation {

        @Test
        @DisplayName("Nature de produits : « Ventes de bovins », produits, compte 701, recette ; le code attend la création")
        void soumetUneNatureDeProduits() {
            UUID demandeId = UUID.randomUUID();
            when(workflowService.submitChange(any(), anyString(), any(), any(), any(), any())).thenReturn(demandeId);

            SubmissionOutput accuse = adapter.initCreer(
                    new CreerNatureInput(" Ventes de bovins ", PRODUITS, RECETTE, " 701 ", null));

            assertEquals(demandeId, accuse.requestId());
            verify(utilsService).hasPermission(Permissions.INIT_CREATE_BUDGET_NATURE);
            ArgumentCaptor<SignalementDoublon> doublon = ArgumentCaptor.forClass(SignalementDoublon.class);
            verify(workflowService).submitChange(eq(MakerCheckerEntityName.BUDGET_NATURE), eq(accuse.entityId().toString()),
                    eq(Map.of("operation", "CREER", "libelle", "Ventes de bovins",
                            "section", "PRODUITS", "sens", "RECETTE", "compteId", ventes.getId().toString())),
                    eq(MakerCheckerOperationType.CREATE), isNull(), doublon.capture());
            assertEquals("ventes de bovins", doublon.getValue().cle());
        }

        @Test
        @DisplayName("Compte inconnu : un compte absent du plan comptable est refusé sous son champ")
        void refuseUnCompteInconnu() {
            CreationContesteeException e = assertThrows(CreationContesteeException.class, () -> adapter.initCreer(
                    new CreerNatureInput("Ventes de bovins", PRODUITS, RECETTE, "7011", null)));

            assertCode("COMPTE_INCONNU", e);
            assertEquals("Le compte 7011 ne figure pas au plan comptable.", e.getMessage());
            assertEquals("compteCode", e.getVerification().constats().getFirst().champ());
            verifyNoInteractions(workflowService);
        }

        @Test
        @DisplayName("Une nature de produits sur un compte de charges est refusée")
        void refuseUnCompteIncoherent() {
            ApiException e = assertThrows(ApiException.class, () -> adapter.initCreer(
                    new CreerNatureInput("Ventes", PRODUITS, RECETTE, "601", null)));

            assertCode("NATURE_INCOHERENTE", e);
        }

        @Test
        @DisplayName("Un compte auxiliaire de tiers ne porte pas de nature")
        void refuseUnCompteAuxiliaire() {
            CompteEntity client = compte("4111001", "Client Dupont");
            client.setIsAuxiliaire(true);
            when(compteRepository.findByCode("4111001")).thenReturn(Optional.of(client));

            ApiException e = assertThrows(ApiException.class, () -> adapter.initCreer(
                    new CreerNatureInput("X", PRODUITS, RECETTE, "4111001", null)));

            assertCode("NATURE_INCOHERENTE", e);
        }

        @Test
        @DisplayName("Une nature de même libellé demande un motif")
        void signaleUnLibelleExistant() {
            when(natureRepository.memeLibelle("ventes de bovins"))
                    .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "NAT-2026-0001 — Ventes de bovins"}));

            CreationContesteeException e = assertThrows(CreationContesteeException.class, () -> adapter.initCreer(
                    new CreerNatureInput("Ventes de bovins", PRODUITS, RECETTE, "701", null)));

            assertCode(Constat.DOUBLON_PROBABLE, e);
            assertEquals(409, e.getStatus().value());
            assertEquals("libelle", e.getVerification().constats().getFirst().champ());
            verifyNoInteractions(workflowService);
        }

        @Test
        @DisplayName("Libellé existant maintenu avec un motif : la demande part, le signalement l'accompagne")
        void maintientUnLibelleExistantAvecMotif() {
            when(natureRepository.memeLibelle("ventes de bovins"))
                    .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "NAT-2026-0001 — Ventes de bovins"}));
            when(workflowService.submitChange(any(), anyString(), any(), any(), any(), any())).thenReturn(UUID.randomUUID());

            adapter.initCreer(new CreerNatureInput("Ventes de bovins", PRODUITS, RECETTE, "701",
                    " Ventes de bovins sur pied, distinctes des carcasses "));

            ArgumentCaptor<SignalementDoublon> doublon = ArgumentCaptor.forClass(SignalementDoublon.class);
            verify(workflowService).submitChange(any(), anyString(), any(), any(), isNull(), doublon.capture());
            assertEquals("Ventes de bovins sur pied, distinctes des carcasses", doublon.getValue().motif());
            assertEquals(1, doublon.getValue().ressemblances().size());
        }

        @Test
        @DisplayName("La vérification rend les constats sans rien écrire")
        void verifierCreationNEcritRien() {
            when(natureRepository.memeLibelle("ventes de bovins"))
                    .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "NAT-2026-0001 — Ventes de bovins"}));

            com.sodepa.erp.share.doublons.VerificationCreation verification = adapter.verifierCreation(
                    new CreerNatureInput("Ventes de bovins", null, RECETTE, "7011", null));

            assertEquals(List.of("section", "compteCode", "libelle"),
                    verification.constats().stream().map(Constat::champ).toList());
            verify(utilsService).hasPermission(Permissions.INIT_CREATE_BUDGET_NATURE);
            verifyNoInteractions(workflowService);
            verify(natureRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Sans habilitation : refus avant toute lecture")
        void refuseSansHabilitation() {
            doThrow(new AccesRefuseException("Habilitation requise"))
                    .when(utilsService).hasPermission(Permissions.INIT_CREATE_BUDGET_NATURE);

            assertThrows(AccesRefuseException.class, () -> adapter.initCreer(
                    new CreerNatureInput("Ventes de bovins", PRODUITS, RECETTE, "701", null)));

            verifyNoInteractions(natureRepository, workflowService);
        }
    }

    @Test
    @DisplayName("Cohérence section, sens et classe de compte")
    void regleDeCoherence() {
        assertTrue(RegleCompteNature.admis(FONCTIONNEMENT, DEPENSE, "601"));
        assertTrue(RegleCompteNature.admis(FONCTIONNEMENT, DEPENSE, "83"));
        assertTrue(RegleCompteNature.admis(PRODUITS, RECETTE, "701"));
        assertTrue(RegleCompteNature.admis(PRODUITS, RECETTE, "88"));
        assertTrue(RegleCompteNature.admis(INVESTISSEMENT, DEPENSE, "244"));
        assertTrue(RegleCompteNature.admis(INVESTISSEMENT, RECETTE, "16"));
        assertFalse(RegleCompteNature.admis(FONCTIONNEMENT, RECETTE, "701"));
        assertFalse(RegleCompteNature.admis(PRODUITS, DEPENSE, "701"));
        assertFalse(RegleCompteNature.admis(PRODUITS, RECETTE, "601"));
        assertFalse(RegleCompteNature.admis(FONCTIONNEMENT, DEPENSE, "82"));
        assertFalse(RegleCompteNature.admis(INVESTISSEMENT, DEPENSE, "16"));
        assertFalse(RegleCompteNature.admis(FONCTIONNEMENT, DEPENSE, "8"));
    }

    @Nested
    @DisplayName("Gestion")
    class Gestion {

        @Test
        @DisplayName("Une modification qui ne change pas le libellé est refusée")
        void refuseUneModificationVide() {
            NatureBudgetaireEntity n = nature("VENTES-BOVINS", true);
            when(natureRepository.findById(n.getId())).thenReturn(Optional.of(n));

            RequeteInvalideException e = assertThrows(RequeteInvalideException.class,
                    () -> adapter.initModifier(new ModifierNatureInput(n.getId(), " Ventes de bovins ")));

            assertCode("AUCUNE_MODIFICATION", e);
        }

        @Test
        @DisplayName("Le journal garde le libellé remplacé : la demande porte les valeurs avant et après")
        void gardeLesValeursRemplacees() {
            NatureBudgetaireEntity n = nature("VENTES-BOVINS", true);
            when(natureRepository.findById(n.getId())).thenReturn(Optional.of(n));

            adapter.initModifier(new ModifierNatureInput(n.getId(), "Ventes de zébus"));
            adapter.initDesactiver(new ChangerEtatInput(n.getId(), "Fusion"));

            verify(workflowService).submitChange(MakerCheckerEntityName.BUDGET_NATURE, n.getId().toString(),
                    Map.of("operation", "MODIFIER", "libelle", "Ventes de zébus",
                            "avant", Map.of("libelle", "Ventes de bovins")),
                    MakerCheckerOperationType.UPDATE);
            verify(workflowService).submitChange(MakerCheckerEntityName.BUDGET_NATURE, n.getId().toString(),
                    Map.of("operation", "DESACTIVER", "motif", "Fusion", "avant", Map.of("actif", true)),
                    MakerCheckerOperationType.DELETE);
        }

        @Test
        @DisplayName("Une nature qui qualifie des lignes d'un exercice en cours ne se désactive pas")
        void refuseUneNatureUtilisee() {
            NatureBudgetaireEntity n = nature("VENTES-BOVINS", true);
            when(natureRepository.findById(n.getId())).thenReturn(Optional.of(n));
            when(usageReferentiels.natureUtilisee(n.getId())).thenReturn(true);

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> adapter.initDesactiver(new ChangerEtatInput(n.getId(), "Fusion")));

            assertCode("NATURE_UTILISEE", e);
            verifyNoInteractions(workflowService);
        }
    }

    @Nested
    @DisplayName("Validation")
    class Decision {

        @Test
        @DisplayName("Validation d'une création : la nature naît active, sur le compte résolu à la demande")
        void valideUneCreation() {
            UUID natureId = id("VENTES-BOVINS");
            MakerCheckerRequestEntity demande = demande(natureId, DemandeNatureEvent.creation(
                    "VENTES-BOVINS", "Ventes de bovins", PRODUITS, RECETTE, ventes.getId()));
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            connecte(VALIDATEUR);

            adapter.decider(new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null));

            ArgumentCaptor<NatureBudgetaireEntity> creee = ArgumentCaptor.forClass(NatureBudgetaireEntity.class);
            verify(natureRepository).saveAndFlush(creee.capture());
            NatureBudgetaireEntity n = creee.getValue();
            assertEquals("VENTES-BOVINS", n.getCode());
            assertEquals(ventes.getId(), n.getCompteId());
            assertEquals(PRODUITS, n.getSection());
            assertTrue(n.isActif());
            assertEquals(CHEF_BUDGET, n.getCreePar());
            assertEquals(VALIDATEUR, n.getValidePar());
            verify(workflowService).update(demande.getId(), MakerCheckerStatus.ACCEPTED, null, VALIDATEUR);
        }

        @Test
        @DisplayName("Validation d'une demande sans code : la nature reçoit NAT-AAAA-NNNN, un code pris est sauté")
        void attribueLeCodeALaCreation() {
            UUID natureId = UUID.randomUUID();
            MakerCheckerRequestEntity demande = demande(natureId, DemandeNatureEvent.creation(
                    null, "Ventes de bovins", PRODUITS, RECETTE, ventes.getId()));
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            connecte(VALIDATEUR);
            when(codes.attribuer(eq("NAT"), eq("seq_code_nature_budget"), any(), any(), eq(4)))
                    .thenReturn("NAT-2026-0001", "NAT-2026-0002");
            when(natureRepository.existsByCode("NAT-2026-0001")).thenReturn(true);

            adapter.decider(new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null));

            ArgumentCaptor<NatureBudgetaireEntity> creee = ArgumentCaptor.forClass(NatureBudgetaireEntity.class);
            verify(natureRepository).saveAndFlush(creee.capture());
            assertEquals("NAT-2026-0002", creee.getValue().getCode());
            assertEquals(natureId, creee.getValue().getId());
        }

        @Test
        @DisplayName("Compte retiré du plan entre la demande et la validation : validation refusée")
        void refuseSiLeCompteADisparu() {
            UUID natureId = id("VENTES-BOVINS");
            MakerCheckerRequestEntity demande = demande(natureId, DemandeNatureEvent.creation(
                    "VENTES-BOVINS", "Ventes de bovins", PRODUITS, RECETTE, UUID.randomUUID()));
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            connecte(VALIDATEUR);

            RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> adapter.decider(
                    new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null)));

            assertCode("COMPTE_INCONNU", e);
            verify(natureRepository, never()).saveAndFlush(any());
            verify(workflowService, never()).update(any(), any(), any(), any());
        }

        @Test
        @DisplayName("L'auteur ne valide pas sa propre demande")
        void refuseLAuteur() {
            UUID natureId = id("VENTES-BOVINS");
            MakerCheckerRequestEntity demande = demande(natureId, DemandeNatureEvent.creation(
                    "VENTES-BOVINS", "Ventes de bovins", PRODUITS, RECETTE, ventes.getId()));
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            connecte(CHEF_BUDGET);

            ConflitMetierException e = assertThrows(ConflitMetierException.class, () -> adapter.decider(
                    new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null)));

            assertCode("VALIDATEUR_EST_AUTEUR", e);
        }
    }

    @Nested
    @DisplayName("Demandes en attente")
    class DemandesEnAttente {

        private PageRecord<DemandeBudgetaireOutput<NatureBudgetaireOutput>> lister(MakerCheckerRequestEntity... demandes) {
            connecte(VALIDATEUR);
            when(demandeRepository.findAllByEntityNameAndStatusAndMakerIdNot(eq(MakerCheckerEntityName.BUDGET_NATURE),
                    eq(MakerCheckerStatus.PENDING), eq(VALIDATEUR), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(demandes), PageRequest.of(0, 20), demandes.length));
            return adapter.demandesEnAttente(PageRequest.of(0, 20));
        }

        @Test
        @DisplayName("Création : la nature proposée, compte résolu, sans fiche en vigueur, avec le nom de l'auteur")
        void montreUneCreation() {
            UUID natureId = id("VENTES-BOVINS");
            MakerCheckerRequestEntity demande = demande(natureId, DemandeNatureEvent.creation(
                    "VENTES-BOVINS", "Ventes de bovins", PRODUITS, RECETTE, ventes.getId()));
            when(utilisateurRepository.findAllById(Set.of(UUID.fromString(CHEF_BUDGET)))).thenReturn(List.of(
                    UtilisateurEntity.builder().id(UUID.fromString(CHEF_BUDGET)).prenom("Awa").nom("Mbarga").build()));

            DemandeBudgetaireOutput<NatureBudgetaireOutput> d = lister(demande).content().getFirst();

            verify(utilsService).hasPermission(Permissions.VALIDATE_OR_REJECT_BUDGET_NATURE);
            assertEquals(demande.getId(), d.id());
            assertEquals(OperationReferentiel.CREER, d.operation());
            assertEquals("Awa Mbarga", d.auteurNom());
            assertNull(d.actuel());
            NatureBudgetaireOutput proposee = d.proposition();
            assertEquals(natureId, proposee.id());
            assertEquals("VENTES-BOVINS", proposee.code());
            assertEquals("701", proposee.compteCode());
            assertEquals("Ventes de marchandises", proposee.compteIntitule());
            assertTrue(proposee.actif());
            assertNull(proposee.validePar());
        }

        @Test
        @DisplayName("Modification : le libellé proposé face au libellé en vigueur, sans toucher à la nature")
        void montreUneModification() {
            NatureBudgetaireEntity enVigueur = nature("VENTES-BOVINS", true);
            when(natureRepository.findById(enVigueur.getId())).thenReturn(Optional.of(enVigueur));
            MakerCheckerRequestEntity demande = demande(enVigueur.getId(),
                    DemandeNatureEvent.modification("Ventes de bovins sur pied"));

            DemandeBudgetaireOutput<NatureBudgetaireOutput> d = lister(demande).content().getFirst();

            assertEquals(OperationReferentiel.MODIFIER, d.operation());
            assertEquals("Ventes de bovins sur pied", d.proposition().libelle());
            assertEquals("Ventes de bovins", d.actuel().libelle());
            assertEquals("701", d.proposition().compteCode());
            assertEquals("Ventes de bovins", enVigueur.getLibelle());
            assertNull(d.auteurNom());
            verify(natureRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Réactivation : distinguée d'une modification, que le type maker-checker confond")
        void distingueUneReactivation() {
            NatureBudgetaireEntity desactivee = nature("VENTES-BOVINS", false);
            desactivee.setMotifDesactivation("Doublon");
            when(natureRepository.findById(desactivee.getId())).thenReturn(Optional.of(desactivee));
            MakerCheckerRequestEntity demande = demande(desactivee.getId(),
                    DemandeNatureEvent.changementEtat(OperationReferentiel.REACTIVER, "Reprise des ventes"));

            DemandeBudgetaireOutput<NatureBudgetaireOutput> d = lister(demande).content().getFirst();

            assertEquals(MakerCheckerOperationType.UPDATE, d.checkerOperationType());
            assertEquals(OperationReferentiel.REACTIVER, d.operation());
            assertEquals("Reprise des ventes", d.motif());
            assertTrue(d.proposition().actif());
            assertNull(d.proposition().motifDesactivation());
            assertFalse(d.actuel().actif());
        }

        @Test
        @DisplayName("Charge illisible : la demande reste listée, sans aperçu, pour pouvoir être rejetée")
        void garderUneDemandeIllisible() {
            MakerCheckerRequestEntity illisible = demande(UUID.randomUUID(),
                    DemandeNatureEvent.modification("Libellé"));
            illisible.setPayload(Map.of("operation", "INCONNUE"));
            UUID natureId = id("VENTES-BOVINS");
            MakerCheckerRequestEntity lisible = demande(natureId, DemandeNatureEvent.creation(
                    "VENTES-BOVINS", "Ventes de bovins", PRODUITS, RECETTE, ventes.getId()));

            List<DemandeBudgetaireOutput<NatureBudgetaireOutput>> demandes = lister(illisible, lisible).content();

            assertEquals(2, demandes.size());
            assertEquals(illisible.getId(), demandes.get(0).id());
            assertNull(demandes.get(0).operation());
            assertNull(demandes.get(0).proposition());
            assertEquals(OperationReferentiel.CREER, demandes.get(1).operation());
        }
    }

    @Test
    @DisplayName("Fiche d'une nature : auteur et validateur par leur nom (#169)")
    void nomsDesActeurs() {
        NatureBudgetaireEntity n = NatureBudgetaireEntity.builder().id(id("6043")).code("6043").libelle("Vaccins")
                .section(FONCTIONNEMENT).sens(DEPENSE).compteId(ventes.getId()).actif(true)
                .creePar(CHEF_BUDGET).creeLe(HORLOGE.instant()).validePar(VALIDATEUR).valideLe(HORLOGE.instant())
                .version(0L).build();
        when(natureRepository.findById(n.getId())).thenReturn(Optional.of(n));
        when(utilisateurRepository.findAllById(Set.of(UUID.fromString(CHEF_BUDGET), UUID.fromString(VALIDATEUR))))
                .thenReturn(List.of(
                        UtilisateurEntity.builder().id(UUID.fromString(CHEF_BUDGET)).prenom("Awa").nom("Mbarga").build(),
                        UtilisateurEntity.builder().id(UUID.fromString(VALIDATEUR)).prenom("Paul").nom("Ndzana").build()));

        var fiche = adapter.consulter(n.getId());

        assertEquals("Awa Mbarga", fiche.creeParNom());
        assertEquals("Paul Ndzana", fiche.valideParNom());
    }
}
