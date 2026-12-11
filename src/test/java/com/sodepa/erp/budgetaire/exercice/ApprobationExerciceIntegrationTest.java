package com.sodepa.erp.budgetaire.exercice;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.exercice.application.inputs.ApprouverExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DeciderDemandeExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DocumentExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.ExerciceBudgetaireOutput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ModifierLigneInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.utils.MakerCheckerStatus;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * US-BUD-102 sur une base réelle : la résolution archivée dans la GED dès la
 * soumission, l'exercice approuvé à la validation, les lignes figées pendant
 * l'attente, et les garde-fous du changelog 53.0 (résolution exigée hors
 * préparation, pièce indélébile tant qu'un exercice la cite).
 *
 * <p>
 * L'horloge des tests est au 30/11/2026 : la résolution de la story, du
 * 15/12/2026, serait future ; on la date du 27/11/2026.
 * </p>
 */
@DisplayName("US-BUD-102 — approbation du CA sur PostgreSQL")
class ApprobationExerciceIntegrationTest extends BudgetaireIntegrationTest {

    private static final LocalDate DATE_RESOLUTION = LocalDate.of(2026, 11, 27);
    private static final byte[] PDF = "%PDF-1.7\nRésolution RES-CA-2026-12 signée".getBytes(StandardCharsets.UTF_8);

    @Autowired private TestEntityManager em;
    @Autowired private ExerciceBudgetaireAdapter adapter;
    @Autowired private LigneBudgetaireAdapter lignes;
    @Autowired private DocumentGedRepository documents;

    private JeuBudgetaire jeu;
    private UUID ligne;

    @BeforeEach
    void preparer() {
        jeu = JeuBudgetaire.enBase(em);
        ligne = jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
    }

    private SubmissionOutput soumettre() {
        connecte(CHEF_BUDGET);
        return adapter.initApprouver(new ApprouverExerciceInput(2027, "RES-CA-2026-12", DATE_RESOLUTION,
                new MockMultipartFile("document", "RES-CA-2026-12.pdf", "application/pdf", PDF)));
    }

    private void valider(SubmissionOutput soumission) {
        connecte(VALIDATEUR);
        adapter.decider(new DeciderDemandeExerciceInput(soumission.requestId(), MakerCheckerStatus.ACCEPTED, null));
        em.flush();
        em.clear();
    }

    private static void assertCode(Throwable e, String code) {
        assertThat(e).isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", code);
    }

    @Test
    @DisplayName("Scénario 1 : résolution archivée dans la GED et liée à l'exercice, puis exercice « approuvé CA » à la validation")
    void approbationEnregistree() {
        SubmissionOutput soumission = soumettre();

        List<DocumentGedEntity> pieces = documents.findByTypeEntiteAndEntiteIdOrderByDateUploadDesc(
                "BUDGET_EXERCICE", jeu.exercice2027);
        assertThat(pieces).singleElement().satisfies(d -> {
            assertThat(d.getCategorieDocumentaire()).isEqualTo("RESOLUTION_CA");
            assertThat(d.getNomFichier()).isEqualTo("RES-CA-2026-12.pdf");
            assertThat(d.getDureeConservationAnnees()).isEqualTo(10);
            assertThat(d.getDescription()).contains("RES-CA-2026-12", "27/11/2026", "budget 2027");
        });
        assertThat(adapter.consulter(2027).etat()).isEqualTo(EtatExercice.EN_PREPARATION);

        valider(soumission);

        ExerciceBudgetaireOutput exercice = adapter.consulter(2027);
        assertThat(exercice.etat()).isEqualTo(EtatExercice.APPROUVE_CA);
        assertThat(exercice.resolutionCa().reference()).isEqualTo("RES-CA-2026-12");
        assertThat(exercice.resolutionCa().date()).isEqualTo(DATE_RESOLUTION);
        assertThat(exercice.resolutionCa().documentId()).isEqualTo(pieces.getFirst().getId());
        assertThat(exercice.resolutionCa().soumisePar()).isEqualTo(CHEF_BUDGET);
        assertThat(exercice.resolutionCa().valideePar()).isEqualTo(VALIDATEUR);
        assertThat(demandeRepository.findById(soumission.requestId()).orElseThrow().getStatus())
                .isEqualTo(MakerCheckerStatus.ACCEPTED);
    }

    @Test
    @DisplayName("En attente : le valideur voit la résolution proposée et l'ouvre ; les lignes ne changent plus")
    void attente() throws Exception {
        SubmissionOutput soumission = soumettre();
        when(minioService.downloadFile(anyString())).thenAnswer(i -> new ByteArrayInputStream(PDF));

        connecte(VALIDATEUR);
        DemandeBudgetaireOutput<ExerciceBudgetaireOutput> demande =
                adapter.demandesEnAttente(PageRequest.of(0, 20)).content().getFirst();
        assertThat(demande.operation()).isEqualTo(OperationReferentiel.APPROUVER);
        assertThat(demande.actuel().etat()).isEqualTo(EtatExercice.EN_PREPARATION);
        assertThat(demande.proposition().etat()).isEqualTo(EtatExercice.APPROUVE_CA);
        FichierExport resolution = adapter.document(
                new DocumentExerciceInput(2027, demande.proposition().resolutionCa().documentId()));
        assertThat(resolution.contenu()).isEqualTo(PDF);
        assertThat(resolution.typeMime()).isEqualTo("application/pdf");

        connecte(CHEF_BUDGET);
        assertThatThrownBy(() -> lignes.initModifier(new ModifierLigneInput(ligne, jeu.ressourcesPropres, 12_000_000L)))
                .satisfies(e -> assertCode(e, "BUDGET_EN_APPROBATION"));
        assertThatThrownBy(this::soumettre).satisfies(e -> assertCode(e, "EXERCICE_DEMANDE_EN_ATTENTE"));
        assertThat(soumission.entityId()).isEqualTo(jeu.exercice2027);
    }

    @Test
    @DisplayName("Rejet : l'exercice reste en préparation, la résolution reste dans la GED, une nouvelle soumission est possible")
    void rejet() {
        SubmissionOutput premiere = soumettre();
        connecte(VALIDATEUR);
        adapter.decider(new DeciderDemandeExerciceInput(premiere.requestId(), MakerCheckerStatus.REJECTED,
                "Résolution non signée"));

        assertThat(adapter.consulter(2027).etat()).isEqualTo(EtatExercice.EN_PREPARATION);
        assertThat(adapter.consulter(2027).resolutionCa()).isNull();
        soumettre();
        assertThat(documents.findByTypeEntiteAndEntiteIdOrderByDateUploadDesc("BUDGET_EXERCICE", jeu.exercice2027))
                .hasSize(2)
                .extracting(DocumentGedEntity::getNumeroVersion).containsExactlyInAnyOrder(1, 2);
    }

    @Test
    @DisplayName("Budget sans ligne : refusé, rien n'est archivé")
    void budgetVide() {
        em.getEntityManager().createQuery("delete from LigneBudgetaireEntity").executeUpdate();

        assertThatThrownBy(this::soumettre).satisfies(e -> assertCode(e, "BUDGET_SANS_LIGNE"));
        assertThat(documents.findByTypeEntiteAndEntiteIdOrderByDateUploadDesc("BUDGET_EXERCICE", jeu.exercice2027))
                .isEmpty();
    }

    @Test
    @DisplayName("Stockage muet ou contenu altéré : 503 ou 409, jamais un document faux")
    void lectureDuDocument() throws Exception {
        valider(soumettre());
        UUID document = adapter.consulter(2027).resolutionCa().documentId();

        when(minioService.downloadFile(anyString())).thenThrow(new IllegalStateException("MinIO absent"));
        assertThatThrownBy(() -> adapter.document(new DocumentExerciceInput(2027, document)))
                .satisfies(e -> assertCode(e, "DOCUMENT_INDISPONIBLE"));

        doAnswer(i -> new ByteArrayInputStream("%PDF-faux".getBytes())).when(minioService).downloadFile(anyString());
        assertThatThrownBy(() -> adapter.document(new DocumentExerciceInput(2027, document)))
                .satisfies(e -> assertCode(e, "DOCUMENT_ALTERE"));
    }

    @Test
    @DisplayName("La base exige la résolution hors préparation (ck_budget_exercice_resolution_ca)")
    void resolutionExigeeParLaBase() {
        assertThatThrownBy(() -> em.getEntityManager().createNativeQuery(
                        "UPDATE budget_exercice SET etat = 'APPROUVE_CA' WHERE annee = 2027").executeUpdate())
                .isInstanceOf(PersistenceException.class)
                .hasStackTraceContaining("ck_budget_exercice_resolution_ca");
    }

    @Test
    @DisplayName("La résolution d'un exercice approuvé ne s'efface pas de la GED (fk_budget_exercice_resolution_ca)")
    void resolutionIndelebile() {
        valider(soumettre());
        UUID document = adapter.consulter(2027).resolutionCa().documentId();

        assertThatThrownBy(() -> em.getEntityManager().createNativeQuery(
                        "DELETE FROM ged_documents WHERE id = :id").setParameter("id", document).executeUpdate())
                .isInstanceOf(PersistenceException.class)
                .hasStackTraceContaining("fk_budget_exercice_resolution_ca");
    }
}
