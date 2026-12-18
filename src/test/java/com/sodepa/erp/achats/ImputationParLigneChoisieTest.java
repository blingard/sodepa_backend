package com.sodepa.erp.achats;

import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationExpressionBesoin;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationMarcheDossier;
import com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository;
import com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.achats.presentation.requests.CreerExpressionBesoinRequest;
import com.sodepa.erp.achats.presentation.requests.CreerMarcheDossierRequest;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables;
import com.sodepa.erp.budgetaire.ligne.application.LignesImputables.LigneImputable;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationDepenseRegie;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieDepenseRepository;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.tresorerie.regies.presentation.requests.EnregistrerDepenseRegieRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Imputation budgétaire des trois saisies qui imputent une dépense : la ligne
 * choisie par son identifiant ({@code ligneBudgetaireId}) fait foi et donne
 * le texte ; sans elle, une référence texte qui désigne plusieurs lignes
 * imputables est refusée ({@code LIGNE_BUDGETAIRE_AMBIGUE}).
 */
class ImputationParLigneChoisieTest {

    private static final String REFERENCE = "P01-A01-01-T01 × NAT-2026-0001";

    private final LignesImputables lignes = mock(LignesImputables.class);
    private final UUID choisie = UUID.randomUUID();

    private final RegleCreationExpressionBesoin expression = new RegleCreationExpressionBesoin(
            mock(ExpressionBesoinRepository.class), mock(UniteOrganisationnelleRepository.class),
            mock(EmployeRepository.class), lignes);
    private final RegleCreationMarcheDossier dossier = new RegleCreationMarcheDossier(mock(MarcheDossierRepository.class),
            mock(FournisseurRepository.class), mock(ExpressionBesoinRepository.class), lignes);
    private final RegleCreationDepenseRegie depense = new RegleCreationDepenseRegie(
            mock(TresorerieRegieDepenseRepository.class), mock(TresorerieRegieRepository.class),
            mock(ParametreConfigurationService.class), lignes);

    @Test
    @DisplayName("ligne choisie imputable : le texte envoyé est remplacé par sa référence, sans autre contrôle du texte")
    void ligneChoisieDonneLeTexte() {
        when(lignes.imputable(choisie)).thenReturn(Optional.of(new LigneImputable(choisie, REFERENCE, "DAF — Tâche", 2026)));

        CreerExpressionBesoinRequest eb = CreerExpressionBesoinRequest.builder().ligneBudgetaireId(choisie)
                .ligneBudgetaireImputation("n'importe quoi").build();
        assertThat(controler(expression, eb).liste()).isEmpty();
        assertThat(eb.getLigneBudgetaireImputation()).isEqualTo(REFERENCE);

        CreerMarcheDossierRequest md = CreerMarcheDossierRequest.builder().ligneBudgetaireId(choisie).build();
        assertThat(controler(dossier, md).liste()).isEmpty();
        assertThat(md.getLigneBudgetaireCode()).isEqualTo(REFERENCE);

        EnregistrerDepenseRegieRequest dr = EnregistrerDepenseRegieRequest.builder().ligneBudgetaireId(choisie)
                .imputationBudgetaire("ancien texte").build();
        assertThat(controler(depense, dr).liste()).isEmpty();
        assertThat(dr.getImputationBudgetaire()).isEqualTo(REFERENCE);

        verify(lignes, never()).existe(anyString());
        verify(lignes, never()).compter(anyString());
    }

    @Test
    @DisplayName("ligne choisie inconnue ou d'un exercice clos : LIGNE_BUDGETAIRE_INTROUVABLE sous ligneBudgetaireId, texte inchangé")
    void ligneChoisieIntrouvable() {
        when(lignes.imputable(choisie)).thenReturn(Optional.empty());

        CreerExpressionBesoinRequest eb = CreerExpressionBesoinRequest.builder().ligneBudgetaireId(choisie)
                .ligneBudgetaireImputation("texte").build();
        assertThat(controler(expression, eb).liste()).extracting(Constat::champ, Constat::code, Constat::bloquant)
                .containsExactly(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE, true));
        assertThat(eb.getLigneBudgetaireImputation()).isEqualTo("texte");

        assertThat(controler(dossier, CreerMarcheDossierRequest.builder().ligneBudgetaireId(choisie).build()).liste())
                .extracting(Constat::champ, Constat::code)
                .containsExactly(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE));
        assertThat(controler(depense, EnregistrerDepenseRegieRequest.builder().ligneBudgetaireId(choisie).build()).liste())
                .extracting(Constat::champ, Constat::code)
                .containsExactly(tuple("ligneBudgetaireId", LignesImputables.INTROUVABLE));
    }

    @Test
    @DisplayName("sans ligne choisie : référence texte ambiguë refusée sous le champ texte, unique acceptée")
    void referenceTexteAmbigue() {
        when(lignes.existe(REFERENCE)).thenReturn(true);
        when(lignes.compter(REFERENCE)).thenReturn(2L);

        assertThat(controler(expression, CreerExpressionBesoinRequest.builder().ligneBudgetaireImputation(REFERENCE).build())
                .liste()).extracting(Constat::champ, Constat::code, Constat::bloquant)
                .containsExactly(tuple("ligneBudgetaireImputation", LignesImputables.AMBIGUE, true));
        Constat ambigu = controler(dossier, CreerMarcheDossierRequest.builder().ligneBudgetaireCode(REFERENCE).build())
                .liste().getFirst();
        assertThat(ambigu.champ()).isEqualTo("ligneBudgetaireCode");
        assertThat(ambigu.code()).isEqualTo(LignesImputables.AMBIGUE);
        assertThat(ambigu.message()).contains("2 lignes");
        assertThat(controler(depense, EnregistrerDepenseRegieRequest.builder().imputationBudgetaire(REFERENCE).build())
                .liste()).extracting(Constat::champ, Constat::code)
                .containsExactly(tuple("imputationBudgetaire", LignesImputables.AMBIGUE));

        when(lignes.compter(REFERENCE)).thenReturn(1L);
        assertThat(controler(expression, CreerExpressionBesoinRequest.builder().ligneBudgetaireImputation(REFERENCE).build())
                .liste()).isEmpty();
        verify(lignes, never()).imputable(org.mockito.ArgumentMatchers.any());
    }

    private static <F> Constats controler(RegleDeCreation<F> regle, F formulaire) {
        Constats constats = new Constats();
        regle.controler(formulaire, constats);
        return constats;
    }
}
