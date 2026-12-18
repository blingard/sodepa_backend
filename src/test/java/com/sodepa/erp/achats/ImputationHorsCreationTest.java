package com.sodepa.erp.achats;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.infrastructure.adapter.circuit.ExpressionBesoinCreateurCircuit;
import com.sodepa.erp.achats.infrastructure.adapter.circuit.MarcheDossierCreateurCircuit;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationExpressionBesoin;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationMarcheDossier;
import com.sodepa.erp.achats.infrastructure.entities.ExpressionBesoinEntity;
import com.sodepa.erp.achats.infrastructure.entities.MarcheDossierEntity;
import com.sodepa.erp.achats.infrastructure.entities.TypeProcedureAchat;
import com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository;
import com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.achats.presentation.requests.CreerExpressionBesoinRequest;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables.LigneImputable;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.circuit.LignesImputablesReferencesCircuit;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.tresorerie.regies.application.RegiesTresorerieService;
import com.sodepa.erp.tresorerie.regies.infrastructure.adapter.circuit.RegieDepenseCreateurCircuit;
import com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationDepenseRegie;
import com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieDepenseEntity;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieDepenseRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.tresorerie.regies.presentation.requests.EnregistrerDepenseRegieRequest;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.DescripteurChamps;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse.TypeChamp;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Imputation budgétaire hors création directe : modification d'une
 * expression de besoin, engagement d'un dossier, création par une étape de
 * circuit (champ {@code ligneBudgetaireId} du formulaire, liste des lignes
 * imputables) et modification de l'entité par une étape. Mêmes contrôles
 * qu'à la création : la ligne choisie fait foi et donne le texte ; sans
 * elle, le texte doit désigner une ligne imputable, et une seule.
 */
class ImputationHorsCreationTest {

    private static final String REFERENCE = "P01-A01-01-T01 × NAT-2026-0001";

    private final LignesImputables lignes = mock(LignesImputables.class);
    private final UUID choisie = UUID.randomUUID();
    private final UUID close = UUID.randomUUID();

    private final ExpressionBesoinRepository besoins = mock(ExpressionBesoinRepository.class);
    private final MarcheDossierRepository dossiers = mock(MarcheDossierRepository.class);
    private final WorkflowService workflow = mock(WorkflowService.class);

    private final RegleCreationExpressionBesoin regleExpression = new RegleCreationExpressionBesoin(besoins,
            mock(UniteOrganisationnelleRepository.class), mock(EmployeRepository.class), lignes);
    private final RegleCreationMarcheDossier regleDossier = new RegleCreationMarcheDossier(dossiers,
            mock(FournisseurRepository.class), besoins, lignes);
    private final RegleCreationDepenseRegie regleDepense = new RegleCreationDepenseRegie(
            mock(TresorerieRegieDepenseRepository.class), mock(TresorerieRegieRepository.class),
            mock(ParametreConfigurationService.class), lignes);

    private final AchatsService achats = service(AchatsService.class, besoins, dossiers, workflow,
            new ObjectMapper().findAndRegisterModules(), regleExpression, regleDossier);

    ImputationHorsCreationTest() {
        LigneImputable ligne = new LigneImputable(choisie, REFERENCE, "DAF — Tâche / Nature", 2026);
        when(lignes.imputable(choisie)).thenReturn(Optional.of(ligne));
        when(lignes.imputable(close)).thenReturn(Optional.empty());
        when(lignes.ligne(choisie)).thenReturn(Optional.of(ligne));
        when(lignes.ligne(close)).thenReturn(Optional.of(new LigneImputable(close, "X × Y", "Ancienne", 2020)));
        when(lignes.existe("ambigu")).thenReturn(true);
        when(lignes.compter("ambigu")).thenReturn(2L);
        when(lignes.existe("unique")).thenReturn(true);
        when(lignes.compter("unique")).thenReturn(1L);
    }

    // ─── 1. Modifications ────────────────────────────────────────────────────

    @Test
    @DisplayName("modification d'une expression de besoin : la ligne choisie donne le texte soumis au circuit")
    @SuppressWarnings("unchecked")
    void modificationLigneChoisie() {
        UUID id = expressionExistante();
        achats.modifierExpressionBesoin(id, CreerExpressionBesoinRequest.builder().motif("Renouvellement du parc")
                .ligneBudgetaireId(choisie).ligneBudgetaireImputation("texte ignoré").build());

        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
        verify(workflow).submitChange(eq(MakerCheckerEntityName.EXPRESSION_BESOIN), eq(id.toString()), payload.capture(),
                eq(MakerCheckerOperationType.UPDATE));
        assertThat(payload.getValue()).containsEntry("ligneBudgetaireImputation", REFERENCE)
                .containsEntry("ligneBudgetaireId", choisie.toString());
    }

    @Test
    @DisplayName("modification d'une expression de besoin : ligne close, texte inconnu ou ambigu refusés, rien n'est soumis")
    void modificationRefusee() {
        UUID id = expressionExistante();

        assertThat(refus(() -> achats.modifierExpressionBesoin(id, CreerExpressionBesoinRequest.builder()
                .ligneBudgetaireId(close).build())))
                .containsExactly(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE));
        assertThat(refus(() -> achats.modifierExpressionBesoin(id, CreerExpressionBesoinRequest.builder()
                .ligneBudgetaireImputation("6011 carburant").build())))
                .containsExactly(tuple("ligneBudgetaireImputation", LignesImputables.INTROUVABLE));
        assertThat(refus(() -> achats.modifierExpressionBesoin(id, CreerExpressionBesoinRequest.builder()
                .ligneBudgetaireImputation("ambigu").build())))
                .containsExactly(tuple("ligneBudgetaireImputation", LignesImputables.AMBIGUE));
        verify(workflow, never()).submitChange(any(), anyString(), any(), any());
    }

    @Test
    @DisplayName("engagement d'un dossier : ligne choisie (elle donne le code), texte ambigu refusé sous ligneBudgetaire")
    @SuppressWarnings("unchecked")
    void engagementBudgetaire() {
        UUID id = UUID.randomUUID();
        when(dossiers.findById(id)).thenReturn(Optional.of(MarcheDossierEntity.builder().id(id)
                .typeProcedure(TypeProcedureAchat.BON_COMMANDE).build()));

        achats.engagerBudget(id, null, choisie);
        ArgumentCaptor<Map<String, Object>> payload = ArgumentCaptor.forClass(Map.class);
        verify(workflow).submitChange(eq(MakerCheckerEntityName.MARCHE_DOSSIER), eq(id.toString()), payload.capture(),
                eq(MakerCheckerOperationType.UPDATE));
        assertThat(payload.getValue()).containsEntry("ligneBudgetaireCode", REFERENCE)
                .containsEntry("ligneBudgetaireId", choisie.toString());

        assertThat(refus(() -> achats.engagerBudget(id, "ambigu")))
                .containsExactly(tuple("ligneBudgetaire", LignesImputables.AMBIGUE));
        assertThat(refus(() -> achats.engagerBudget(id, "x", close)))
                .containsExactly(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE));
        // Sans ligne ni texte : rien à contrôler, comme avant.
        achats.engagerBudget(id, null);
    }

    // ─── 2. Création par une étape de circuit ────────────────────────────────

    @Test
    @DisplayName("formulaires d'étape : ligneBudgetaireId proposé comme REFERENCE aux lignes imputables, après le texte")
    void champDuFormulaireDEtape() {
        List<CreateurEntite<?>> createurs = List.of(createurExpression(), createurDossier(), createurDepense());
        Map<String, String> champsTexte = Map.of("EXPRESSION_BESOIN", "ligneBudgetaireImputation",
                "MARCHE_DOSSIER", "ligneBudgetaireCode", "REGIE_DEPENSE", "imputationBudgetaire");
        Map<String, Class<?>> entites = Map.of("EXPRESSION_BESOIN", ExpressionBesoinEntity.class,
                "MARCHE_DOSSIER", MarcheDossierEntity.class, "REGIE_DEPENSE", TresorerieRegieDepenseEntity.class);
        for (CreateurEntite<?> c : createurs) {
            List<ChampModifiableResponse> champs = DescripteurChamps.pourFormulaire(c.formulaire(), c.references(),
                    c.champsIgnores(), entites.get(c.type()));
            List<String> cles = champs.stream().map(ChampModifiableResponse::cle).toList();
            assertThat(cles.indexOf("ligneBudgetaireId")).as(c.type())
                    .isEqualTo(cles.indexOf(champsTexte.get(c.type())) + 1);
            ChampModifiableResponse champ = champs.get(cles.indexOf("ligneBudgetaireId"));
            assertThat(champ.type()).isEqualTo(TypeChamp.REFERENCE);
            assertThat(champ.libelle()).isEqualTo("Ligne budgétaire");
            assertThat(champ.reference()).isEqualTo(LignesImputablesReferencesCircuit.TYPE);
            assertThat(champ.obligatoire()).isFalse();
            assertThat(c.references().get("ligneBudgetaireId")).isEqualTo(ReferenceCible.parId(LignesImputablesReferencesCircuit.TYPE));
        }
    }

    @Test
    @DisplayName("saisie d'étape : même contrôle qu'à la création directe (ligne close refusée sous ligneBudgetaireId)")
    void controleDeLaSaisieDEtape() {
        var dossier = new MarcheDossierCreateurCircuit.CreationMarcheDossierCircuit("Aliment bétail", null,
                UUID.randomUUID(), null, close, null, "Tourteau", java.math.BigDecimal.TEN, null,
                java.math.BigDecimal.ONE, null);
        assertThat(constats(createurDossier().regle(), dossier)).contains(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE));

        var depense = new RegieDepenseCreateurCircuit.CreationDepenseRegieCircuit(UUID.randomUUID(),
                java.time.LocalDate.now(), "Garage", "Carburant", "ambigu", null, java.math.BigDecimal.TEN, null);
        assertThat(constats(createurDepense().regle(), depense)).contains(tuple("imputationBudgetaire", LignesImputables.AMBIGUE));

        var expression = new ExpressionBesoinCreateurCircuit.CreationExpressionBesoinCircuit(UUID.randomUUID(), null,
                choisie, "Renouvellement du parc", "Pneus de tracteur", null, null, java.math.BigDecimal.ONE,
                java.math.BigDecimal.TEN);
        assertThat(constats(createurExpression().regle(), expression))
                .doesNotContain(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE));
    }

    @Test
    @DisplayName("création au terme du circuit : ligne close refusée avant toute écriture")
    void creationAuTermeDuCircuit() {
        assertThat(refus(() -> achats.creerExpressionBesoinDepuisCircuit(CreerExpressionBesoinRequest.builder()
                .ligneBudgetaireId(close).build())))
                .containsExactly(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE));
        verify(besoins, never()).save(any());

        TresorerieRegieRepository regies = mock(TresorerieRegieRepository.class);
        RegiesTresorerieService service = service(RegiesTresorerieService.class, regies, regleDepense,
                new ObjectMapper().findAndRegisterModules());
        assertThat(refus(() -> service.enregistrerDepenseDepuisCircuit(EnregistrerDepenseRegieRequest.builder()
                .regieId(UUID.randomUUID()).ligneBudgetaireId(close).build())))
                .containsExactly(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE));
        verifyNoInteractions(regies);
    }

    @Test
    @DisplayName("liste des lignes imputables d'une étape : options par identifiant ; une ligne close s'affiche encore")
    void listeDesLignes() {
        LignesImputablesReferencesCircuit liste = new LignesImputablesReferencesCircuit(lignes);
        when(lignes.rechercher("p01")).thenReturn(List.of(new LigneImputable(choisie, REFERENCE, "DAF — Tâche / Nature", 2026)));

        assertThat(liste.rechercher("p01", 10)).containsExactly(new OptionReference(choisie.toString(), REFERENCE,
                REFERENCE + " — DAF — Tâche / Nature (exercice 2026)"));
        assertThat(liste.trouver(choisie.toString(), ReferenceCible.Cle.ID)).isPresent();
        assertThat(liste.trouver(close.toString(), ReferenceCible.Cle.ID)).map(OptionReference::libelle)
                .hasValue("X × Y — Ancienne (exercice 2020)");
        assertThat(liste.trouver("pas un identifiant", ReferenceCible.Cle.ID)).isEmpty();
        assertThat(liste.trouver(" ", ReferenceCible.Cle.ID)).isEmpty();
    }

    // ─── Modification de l'entité par une étape ──────────────────────────────

    @Test
    @DisplayName("modification par une étape : la ligne choisie réécrit le texte, un texte seul efface la ligne, refus levés")
    void modificationParUneEtape() {
        Map<String, Object> champs = new HashMap<>(Map.of("ligneBudgetaireId", choisie.toString()));
        createurExpression().controlerModification(champs);
        assertThat(champs).containsEntry("ligneBudgetaireImputation", REFERENCE);

        Map<String, Object> texte = new HashMap<>(Map.of("ligneBudgetaireCode", "unique"));
        createurDossier().controlerModification(texte);
        assertThat(texte).containsEntry("ligneBudgetaireCode", "unique").containsEntry("ligneBudgetaireId", null);

        assertThat(refus(() -> createurDepense().controlerModification(new HashMap<>(Map.of("imputationBudgetaire", "ambigu")))))
                .containsExactly(tuple("imputationBudgetaire", LignesImputables.AMBIGUE));
        assertThat(refus(() -> createurExpression().controlerModification(new HashMap<>(Map.of("ligneBudgetaireId", close)))))
                .containsExactly(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE));

        Map<String, Object> autre = new LinkedHashMap<>(Map.of("motif", "Autre motif"));
        createurExpression().controlerModification(autre);
        assertThat(autre).containsOnlyKeys("motif");
        verify(lignes, never()).existe("Autre motif");
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    private UUID expressionExistante() {
        UUID id = UUID.randomUUID();
        when(besoins.findById(id)).thenReturn(Optional.of(ExpressionBesoinEntity.builder().id(id).numero("EB-2026-0001")
                .motif("Ancien motif").lignes(new ArrayList<>()).build()));
        return id;
    }

    private ExpressionBesoinCreateurCircuit createurExpression() {
        return new ExpressionBesoinCreateurCircuit(mock(AchatsService.class), mock(EmployeRepository.class),
                mock(UserRepository.class), mock(UniteOrganisationnelleRepository.class), regleExpression);
    }

    private MarcheDossierCreateurCircuit createurDossier() {
        return new MarcheDossierCreateurCircuit(mock(AchatsService.class), mock(FournisseurRepository.class), besoins,
                regleDossier);
    }

    private RegieDepenseCreateurCircuit createurDepense() {
        return new RegieDepenseCreateurCircuit(mock(RegiesTresorerieService.class), mock(TresorerieRegieRepository.class),
                regleDepense);
    }

    private static <F> List<org.assertj.core.groups.Tuple> constats(com.sodepa.erp.share.doublons.RegleDeCreation<F> regle,
                                                                   F formulaire) {
        Constats constats = new Constats();
        regle.controler(formulaire, constats);
        return constats.liste().stream().map(c -> tuple(c.champ(), c.code())).toList();
    }

    /** Champ et code des refus levés. */
    private static List<org.assertj.core.groups.Tuple> refus(Runnable action) {
        Throwable t = org.assertj.core.api.Assertions.catchThrowable(action::run);
        assertThat(t).isInstanceOf(CreationContesteeException.class);
        return ((CreationContesteeException) t).getVerification().constats().stream()
                .map(c -> tuple(c.champ(), c.code())).toList();
    }

    /** Service réel : les dépendances fournies à leur place, les autres simulées. */
    @SuppressWarnings("unchecked")
    private static <T> T service(Class<T> classe, Object... fournis) {
        Constructor<?> constructeur = classe.getDeclaredConstructors()[0];
        constructeur.setAccessible(true);
        List<Object> arguments = new ArrayList<>();
        for (Class<?> type : constructeur.getParameterTypes()) {
            Object fourni = null;
            for (Object f : fournis) {
                if (type.isInstance(f)) {
                    fourni = f;
                }
            }
            arguments.add(fourni != null ? fourni : mock(type));
        }
        try {
            return (T) constructeur.newInstance(arguments.toArray());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(classe.getSimpleName(), e);
        }
    }
}
