package com.sodepa.erp.workflow.application.creation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.circuit.LignesImputablesReferencesCircuit;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse.TypeChamp;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Création par une étape : une ligne budgétaire choisie qui n'existe pas est
 * refusée comme à la création directe ({@code LIGNE_BUDGETAIRE_INTROUVABLE}
 * sous {@code ligneBudgetaireId}) ; les autres références gardent le refus
 * générique des circuits ({@code REFERENCE_INTROUVABLE}).
 */
class ReferenceIntrouvableParEtapeTest {

    private static final String TYPE = "SAISIE_TEST";
    private static final String TIERS = "TIERS_TEST";

    /** Formulaire de création minimal : une ligne choisie, un tiers. */
    public static class Formulaire {
        public UUID ligneBudgetaireId;
        public String tiersId;
    }

    private final CatalogueEntitesCircuit catalogue = mock(CatalogueEntitesCircuit.class);
    private final LignesImputables lignes = mock(LignesImputables.class);
    private final FournisseurReferences tiers = mock(FournisseurReferences.class,
            org.mockito.Mockito.withSettings().defaultAnswer(org.mockito.Mockito.CALLS_REAL_METHODS));

    @SuppressWarnings("unchecked")
    private final OperationsEnAttente operations = new OperationsEnAttente(
            mock(WorkflowOperationEnAttenteRepository.class), catalogue, new ObjectMapper(), mock(Validator.class),
            mock(MinioService.class), mock(NotificationService.class), mock(UserRepository.class),
            mock(ObjectProvider.class), mock(ControleCreation.class));

    private final List<ChampModifiableResponse> champs = List.of(
            new ChampModifiableResponse("ligneBudgetaireId", "Ligne budgétaire", TypeChamp.REFERENCE, null, false,
                    List.of(), LignesImputablesReferencesCircuit.TYPE, false, null),
            new ChampModifiableResponse("tiersId", "Tiers", TypeChamp.REFERENCE, null, false,
                    List.of(), TIERS, false, null));

    @SuppressWarnings("unchecked")
    ReferenceIntrouvableParEtapeTest() {
        CreateurEntite<Object> createur = mock(CreateurEntite.class);
        when(createur.formulaire()).thenReturn((Class<Object>) (Class<?>) Formulaire.class);
        when(catalogue.createur(TYPE)).thenReturn(Optional.of(createur));
        when(catalogue.references(LignesImputablesReferencesCircuit.TYPE))
                .thenReturn(Optional.of(new LignesImputablesReferencesCircuit(lignes)));
        when(catalogue.references(TIERS)).thenReturn(Optional.of(tiers));
        when(lignes.ligne(any())).thenReturn(Optional.empty());
        when(tiers.trouver(any(), any())).thenReturn(Optional.empty());
    }

    @Test
    @DisplayName("ligne budgétaire inconnue : LIGNE_BUDGETAIRE_INTROUVABLE sous ligneBudgetaireId, comme la création directe")
    void ligneInconnue() {
        Throwable refus = catchThrowable(() -> operations.verifier(TYPE, champs,
                Map.of("ligneBudgetaireId", UUID.randomUUID().toString()), Set.of(), Set.of()));

        assertThat(refus).isInstanceOf(CreationContesteeException.class);
        assertThat(((ApiException) refus).getCode()).isEqualTo(LignesImputables.INTROUVABLE);
        assertThat(((CreationContesteeException) refus).getVerification().constats())
                .extracting(Constat::champ, Constat::code, Constat::bloquant)
                .containsExactly(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE, true));
    }

    @Test
    @DisplayName("autre référence inconnue : refus générique REFERENCE_INTROUVABLE inchangé")
    void autreReferenceInchangee() {
        Throwable refus = catchThrowable(() -> operations.verifier(TYPE, champs,
                Map.of("tiersId", "T-404"), Set.of(), Set.of()));

        assertThat(refus).isNotInstanceOf(CreationContesteeException.class).isInstanceOf(ApiException.class);
        assertThat(((ApiException) refus).getCode()).isEqualTo("REFERENCE_INTROUVABLE");
        assertThat(refus.getMessage()).contains("Tiers").contains("T-404");
    }
}
