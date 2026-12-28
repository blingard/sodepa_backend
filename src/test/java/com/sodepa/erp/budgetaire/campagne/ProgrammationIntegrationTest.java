package com.sodepa.erp.budgetaire.campagne;

import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtatEtape;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;
import com.sodepa.erp.budgetaire.programmation.application.inputs.DossierProgrammeInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ExporterCampagneInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerEvaluationInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerPerformanceInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.RenvoyerDossierInput;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ReviserCdmtInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.CdmtOutput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.EvaluationOutput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.PerformanceOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.EvaluationAdapter;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CdmtEntity;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CircuitDossier;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.MontantCdmt;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Évaluation, CDMT et projets de performance (US-BUD-504, US-BUD-505, US-BUD-506)")
class ProgrammationIntegrationTest extends AvecCampagne {

    @Autowired private EvaluationAdapter evaluations;

    private DossierProgrammeInput programme() {
        return new DossierProgrammeInput(N, jeu.programme);
    }

    @Test
    @DisplayName("Rapport d'évaluation : pré-rempli avec 2026, analysé, puis déposé comme livrable de l'étape 8")
    void evaluation() {
        campagneOuverte();
        connecte(dpd);
        EvaluationOutput genere = evaluations.genererEvaluation(N);

        assertThat(genere.contenu().annee()).isEqualTo(2026);
        assertThat(genere.contenu().programmes()).singleElement().satisfies(p -> {
            assertThat(p.code()).isEqualTo("IT-P01");
            assertThat(p.depenses().credit()).isEqualTo(12_000_000L);
            assertThat(p.depenses().engage()).isEqualTo(5_000_000L);
            assertThat(p.depenses().liquide()).isEqualTo(3_000_000L);
        });
        assertThatThrownBy(() -> evaluations.deposerEvaluation(N)).satisfies(refus("SYNTHESE_OBLIGATOIRE"));

        evaluations.redigerEvaluation(new RedigerEvaluationInput(N, "Exécution lente", List.of(
                new RedigerEvaluationInput.Analyse(jeu.programme, "Vaccins livrés en retard"))));
        EvaluationOutput depose = evaluations.deposerEvaluation(N);

        assertThat(depose.etat()).isEqualTo(EtatDossier.VALIDE);
        assertThat(depose.analyses()).singleElement().satisfies(a ->
                assertThat(a.analyse()).isEqualTo("Vaccins livrés en retard"));
        assertThat(etape(EtapeCampagne.EVALUATION).etat()).isEqualTo(EtatEtape.FAITE);
        assertThat(new String(evaluations.exporterEvaluation(new ExporterCampagneInput(N, FormatExport.PDF)).contenu(),
                0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    @DisplayName("CDMT 2026-2028 repris pour 2027-2029 : deux années reprises, la troisième à saisir")
    void revisionDuCdmt() {
        em.persist(CdmtEntity.builder().id(UUID.randomUUID()).exerciceId(exercice2026).programmeId(jeu.programme)
                .circuit(new CircuitDossier(EtatDossier.VALIDE, null, "chef", null, "bureau", null))
                .montants(new ArrayList<>(List.of(new MontantCdmt(jeu.campagneVaccination, 2026, 9_000_000L),
                        new MontantCdmt(jeu.campagneVaccination, 2027, 10_000_000L),
                        new MontantCdmt(jeu.campagneVaccination, 2028, 11_000_000L)))).build());
        em.flush();
        em.clear();
        campagneOuverte();
        connecte(chefProgramme);

        CdmtOutput repris = cdmts.consulterCdmt(programme());

        assertThat(repris.reprisDe()).isEqualTo(2026);
        assertThat(repris.annees()).containsExactly(2027, 2028, 2029);
        assertThat(repris.activites()).filteredOn(a -> a.activiteId().equals(jeu.campagneVaccination)).singleElement()
                .satisfies(a -> assertThat(a.montants()).containsExactly(10_000_000L, 11_000_000L, null));
        assertThat(repris.aSaisir()).contains("IT-P01-A01-01");
        assertThatThrownBy(() -> cdmts.soumettreCdmt(programme())).isInstanceOf(ApiException.class);
    }

    @Test
    @DisplayName("Le CDMT validé par le bureau du groupe est figé ; seul le chef du programme le révise")
    void validationDuCdmt() {
        campagneOuverte();
        groupeSigne();
        ReviserCdmtInput saisie = new ReviserCdmtInput(N, jeu.programme, List.of(
                activite(jeu.campagneVaccination, 10_000_000L), activite(jeu.suiviSanitaire, 1_000_000L)));
        connecte(directeur);
        assertThatThrownBy(() -> cdmts.reviserCdmt(saisie)).isInstanceOf(AccesRefuseException.class);

        connecte(chefProgramme);
        assertThat(cdmts.reviserCdmt(saisie).totaux()).containsExactly(11_000_000L, 11_000_000L, 11_000_000L);
        cdmts.soumettreCdmt(programme());
        assertThat(etape(EtapeCampagne.REVISION_CDMT).etat()).isEqualTo(EtatEtape.FAITE);
        connecte(chefBudget);
        assertThatThrownBy(() -> cdmts.validerCdmt(programme())).as("simple membre").isInstanceOf(AccesRefuseException.class);
        connecte(president);
        cdmts.validerCdmt(programme());

        connecte(chefProgramme);
        assertThatThrownBy(() -> cdmts.reviserCdmt(saisie)).satisfies(refus("DOSSIER_FIGE"));
        assertThat(cdmts.consulterProgrammation(N).totaux()).containsExactly(11_000_000L, 11_000_000L, 11_000_000L);
    }

    @Test
    @DisplayName("Projet de performance : repris du CDMT validé, insoumettable tant qu'une activité n'a pas de cible")
    void projetDePerformance() {
        campagneOuverte();
        groupeSigne();
        connecte(chefProgramme);
        cdmts.reviserCdmt(new ReviserCdmtInput(N, jeu.programme, List.of(activite(jeu.campagneVaccination, 10_000_000L),
                activite(jeu.suiviSanitaire, 1_000_000L))));
        cdmts.soumettreCdmt(programme());
        connecte(president);
        cdmts.validerCdmt(programme());
        connecte(chefProgramme);

        PerformanceOutput repris = performances.consulterPerformance(programme());
        assertThat(repris.activites()).hasSize(2).allSatisfy(a ->
                assertThat(a.indicateurs()).singleElement().satisfies(i -> assertThat(i.cible()).isEqualByComparingTo("90")));

        performances.redigerPerformance(new RedigerPerformanceInput(N, jeu.programme, "Protéger", "Vacciner", "Équipes",
                List.of(cible(jeu.campagneVaccination), new RedigerPerformanceInput.ActivitePerformanceSaisie(
                        jeu.suiviSanitaire, List.of(new RedigerPerformanceInput.CibleActivite("Visites", "visite", null))))));
        assertThatThrownBy(() -> performances.soumettrePerformance(programme())).isInstanceOf(ApiException.class)
                .hasMessageContaining("IT-P01-A01-02");
    }

    @Test
    @DisplayName("Un dossier renvoyé par le groupe revient à son auteur avec le motif et rouvre l'étape")
    void renvoi() {
        campagneOuverte();
        groupeSigne();
        connecte(chefProgramme);
        cdmts.reviserCdmt(new ReviserCdmtInput(N, jeu.programme, List.of(activite(jeu.campagneVaccination, 1L),
                activite(jeu.suiviSanitaire, 1L))));
        cdmts.soumettreCdmt(programme());
        connecte(secretaire);

        CdmtOutput rendu = cdmts.renvoyerCdmt(new RenvoyerDossierInput(N, jeu.programme, "Montants à justifier"));

        assertThat(rendu.dossier().etat()).isEqualTo(EtatDossier.BROUILLON);
        assertThat(rendu.dossier().motifRenvoi()).isEqualTo("Montants à justifier");
        assertThat(etape(EtapeCampagne.REVISION_CDMT).etat()).isNotEqualTo(EtatEtape.FAITE);
        assertThat(messagesPour(chefProgramme)).extracting(MessageBudget::message).contains("Montants à justifier");
    }
}
