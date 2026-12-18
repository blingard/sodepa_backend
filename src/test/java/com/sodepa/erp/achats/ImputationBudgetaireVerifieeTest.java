package com.sodepa.erp.achats;

import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationExpressionBesoin;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationMarcheDossier;
import com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository;
import com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.achats.presentation.requests.CreerExpressionBesoinRequest;
import com.sodepa.erp.achats.presentation.requests.CreerMarcheDossierRequest;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LignesImputablesAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationDepenseRegie;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieDepenseRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.tresorerie.regies.presentation.requests.EnregistrerDepenseRegieRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * La référence d'une ligne budgétaire reste un texte, mais son existence est
 * vérifiée côté serveur : refus {@code LIGNE_BUDGETAIRE_INTROUVABLE} sous le
 * champ de chaque entité ; champ vide accepté (facultatif). L'unité de mesure
 * d'un article accepte « Kg » ou « Sac » (1 à 30 caractères, la colonne).
 */
class ImputationBudgetaireVerifieeTest {

    private final LignesImputables lignes = mock(LignesImputables.class);

    @Test
    @DisplayName("Expression de besoin : imputation inconnue refusée sous ligneBudgetaireImputation, connue ou vide acceptée")
    void expressionBesoin() {
        RegleCreationExpressionBesoin regle = new RegleCreationExpressionBesoin(mock(ExpressionBesoinRepository.class),
                mock(UniteOrganisationnelleRepository.class), mock(EmployeRepository.class), lignes);
        when(lignes.existe("P01-A01-01-T01 × NAT-2026-0001")).thenReturn(true);

        assertRefus(controler(regle, CreerExpressionBesoinRequest.builder().ligneBudgetaireImputation("6011 carburant").build()),
                "ligneBudgetaireImputation");
        assertTrue(controler(regle, CreerExpressionBesoinRequest.builder()
                .ligneBudgetaireImputation("P01-A01-01-T01 × NAT-2026-0001").build()).liste().isEmpty());
        assertTrue(controler(regle, CreerExpressionBesoinRequest.builder().ligneBudgetaireImputation("  ").build()).liste().isEmpty());
        assertTrue(controler(regle, CreerExpressionBesoinRequest.builder().build()).liste().isEmpty());
        verify(lignes, times(2)).existe(anyString());
    }

    @Test
    @DisplayName("Dossier de marché : ligne inconnue refusée sous ligneBudgetaireCode")
    void marcheDossier() {
        RegleCreationMarcheDossier regle = new RegleCreationMarcheDossier(mock(MarcheDossierRepository.class),
                mock(FournisseurRepository.class), mock(ExpressionBesoinRepository.class), lignes);
        assertRefus(controler(regle, CreerMarcheDossierRequest.builder().ligneBudgetaireCode("LIGNE-X").build()),
                "ligneBudgetaireCode");
        when(lignes.existe("LIGNE-X")).thenReturn(true);
        assertTrue(controler(regle, CreerMarcheDossierRequest.builder().ligneBudgetaireCode("LIGNE-X").build()).liste().isEmpty());
        assertTrue(controler(regle, CreerMarcheDossierRequest.builder().build()).liste().isEmpty());
    }

    @Test
    @DisplayName("Dépense de régie : imputation inconnue refusée sous imputationBudgetaire")
    void depenseRegie() {
        ParametreConfigurationService parametres = mock(ParametreConfigurationService.class);
        RegleCreationDepenseRegie regle = new RegleCreationDepenseRegie(mock(TresorerieRegieDepenseRepository.class),
                mock(TresorerieRegieRepository.class), parametres, lignes);
        assertRefus(controler(regle, EnregistrerDepenseRegieRequest.builder().imputationBudgetaire("Carburant").build()),
                "imputationBudgetaire");
        when(lignes.existe("Carburant")).thenReturn(true);
        assertTrue(controler(regle, EnregistrerDepenseRegieRequest.builder().imputationBudgetaire("Carburant").build())
                .liste().isEmpty());
        assertTrue(controler(regle, EnregistrerDepenseRegieRequest.builder().build()).liste().isEmpty());
    }

    @Test
    @DisplayName("Adaptateur : référence compactée (casse, accents, espaces, ponctuation ignorés), exercices non clos ; vide jamais imputable")
    void adaptateur() {
        LigneBudgetaireRepository repository = mock(LigneBudgetaireRepository.class);
        LignesImputablesAdapter adapter = new LignesImputablesAdapter(repository);
        when(repository.referenceImputable(anyString(), eq("p01a0101t01nat20260001"), anyCollection())).thenReturn(true);

        assertTrue(adapter.existe(" p01-a01-01-T01  ×  Nat-2026-0001 "));
        assertFalse(adapter.existe("P01-A01-01-T01 × NAT-2026-0002"));
        assertFalse(adapter.existe(" × - "));
        assertFalse(adapter.existe(null));
        verify(repository, times(2)).referenceImputable(anyString(), anyString(),
                eq(List.of("EN_PREPARATION", "APPROUVE_CA", "EXECUTOIRE")));
        assertEquals("p01a0101t01nat20260001", LignesImputablesAdapter.compacter("P01-A01-01-T01 × NAT-2026-0001"));
    }

    @Test
    @DisplayName("Unité de mesure d'un article : « Kg », « Sac » acceptés ; vide ou plus de 30 caractères refusés")
    void uniteMesure() {
        try (var fabrique = Validation.buildDefaultValidatorFactory()) {
            Validator validator = fabrique.getValidator();
            for (String unite : List.of("Kg", "Sac", "U", "x".repeat(30))) {
                assertTrue(violations(validator, unite).isEmpty(), unite);
                assertTrue(validator.validate(CreerMarcheDossierRequest.LigneMarcheDossierRequest.builder()
                        .uniteMesure(unite).build()).stream()
                        .noneMatch(v -> v.getPropertyPath().toString().equals("uniteMesure")), unite);
            }
            for (String unite : List.of("", "x".repeat(31))) {
                Set<ConstraintViolation<CreerExpressionBesoinRequest.LigneExpressionBesoinRequest>> v = violations(validator, unite);
                assertEquals(1, v.size(), unite);
                assertEquals("UNIT_OF_MEASURE_LENGTH_1_TO_30", v.iterator().next().getMessage());
            }
        }
    }

    private static Set<ConstraintViolation<CreerExpressionBesoinRequest.LigneExpressionBesoinRequest>> violations(
            Validator validator, String unite) {
        return validator.validateProperty(CreerExpressionBesoinRequest.LigneExpressionBesoinRequest.builder()
                .designation("Aliment").quantite(BigDecimal.ONE).uniteMesure(unite).build(), "uniteMesure");
    }

    private static <F> Constats controler(com.sodepa.erp.share.doublons.RegleDeCreation<F> regle, F formulaire) {
        Constats constats = new Constats();
        regle.controler(formulaire, constats);
        return constats;
    }

    private static void assertRefus(Constats constats, String champ) {
        assertEquals(1, constats.liste().size(), constats.liste().toString());
        Constat refus = constats.liste().getFirst();
        assertEquals(champ, refus.champ());
        assertEquals("LIGNE_BUDGETAIRE_INTROUVABLE", refus.code());
        assertTrue(refus.bloquant());
    }
}
