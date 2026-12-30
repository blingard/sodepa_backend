package com.sodepa.erp.budgetaire.ligne;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ListerLignesInput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ModifierLigneInput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.LigneBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.TotalSectionOutput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.UsageReferentielsLignes;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.utils.MakerCheckerStatus;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * US-BUD-109 sur une base réelle : le circuit d'une ligne, de la demande à la
 * ligne en vigueur, les contraintes du changelog 39.0 et les requêtes JPQL
 * du dépôt (recherche, totaux, branche, usage des référentiels).
 */
@DisplayName("US-BUD-109 — lignes budgétaires sur PostgreSQL")
class LigneBudgetaireIntegrationTest extends BudgetaireIntegrationTest {

    private static final long DIX_MILLIONS = 10_000_000L;

    @Autowired private TestEntityManager em;
    @Autowired private LigneBudgetaireAdapter adapter;
    @Autowired private LigneBudgetaireRepository ligneRepository;
    @Autowired private UsageReferentielsLignes usage;
    @Autowired private ExecutionBudgetaire execution;

    private JeuBudgetaire jeu;

    @BeforeEach
    void preparer() {
        jeu = JeuBudgetaire.enBase(em);
    }

    /** Le chef du budget demande, le valideur accepte : rend l'identifiant de la ligne. */
    private UUID ligneValidee(UUID element, UUID nature, UUID source, long credit) {
        connecte(CHEF_BUDGET);
        var soumission = adapter.initCreer(new CreerLigneInput(jeu.exercice2027, jeu.structureNdokayo, element, nature,
                source, credit));
        connecte(VALIDATEUR);
        adapter.decider(new DeciderDemandeInput(soumission.requestId(), MakerCheckerStatus.ACCEPTED, null));
        em.flush();
        em.clear();
        return soumission.entityId();
    }

    private UUID vaccinsValides() {
        return ligneValidee(jeu.achatVaccins, jeu.produitsVeterinaires, jeu.ressourcesPropres, DIX_MILLIONS);
    }

    private ListerLignesInput lignes2027(SectionBudgetaire section) {
        return new ListerLignesInput(PageRequest.of(0, 20), jeu.exercice2027, null, null, null, null, section);
    }

    private static void assertCode(Throwable e, String code) {
        assertThat(e).isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", code);
    }

    @Test
    @DisplayName("Création : demande en base, vue du seul valideur, puis ligne en vigueur après validation")
    void circuitComplet() {
        connecte(CHEF_BUDGET);
        var soumission = adapter.initCreer(new CreerLigneInput(jeu.exercice2027, jeu.structureNdokayo,
                jeu.achatVaccins, jeu.produitsVeterinaires, jeu.ressourcesPropres, DIX_MILLIONS));

        MakerCheckerRequestEntity demande = demandeRepository.findById(soumission.requestId()).orElseThrow();
        assertThat(demande.getStatus()).isEqualTo(MakerCheckerStatus.PENDING);
        assertThat(demande.getMakerId()).isEqualTo(CHEF_BUDGET);
        assertThat(ligneRepository.findById(soumission.entityId())).isEmpty();

        assertThat(adapter.demandesEnAttente(PageRequest.of(0, 20)).content())
                .as("l'auteur ne voit pas sa propre demande").isEmpty();
        connecte(VALIDATEUR);
        List<DemandeBudgetaireOutput<LigneBudgetaireOutput>> aTrancher =
                adapter.demandesEnAttente(PageRequest.of(0, 20)).content();
        assertThat(aTrancher).singleElement().satisfies(d -> {
            assertThat(d.proposition().creditInitial()).isEqualTo(DIX_MILLIONS);
            assertThat(d.proposition().compteCode()).isEqualTo("IT6043");
        });

        adapter.decider(new DeciderDemandeInput(soumission.requestId(), MakerCheckerStatus.ACCEPTED, null));
        em.flush();
        em.clear();

        LigneBudgetaireEntity ligne = ligneRepository.findById(soumission.entityId()).orElseThrow();
        assertThat(ligne.getCreditInitial()).isEqualTo(DIX_MILLIONS);
        assertThat(ligne.getCreePar()).isEqualTo(CHEF_BUDGET);
        assertThat(ligne.getValidePar()).isEqualTo(VALIDATEUR);
        assertThat(demandeRepository.findById(soumission.requestId()).orElseThrow().getStatus())
                .isEqualTo(MakerCheckerStatus.ACCEPTED);

        LigneBudgetaireOutput fiche = adapter.consulter(ligne.getId());
        assertThat(fiche.structureIntitule()).isEqualTo("Ranch de Ndokayo");
        assertThat(fiche.elementCode()).isEqualTo("IT-P01-A01-01-T01");
        assertThat(fiche.sourceCode()).isEqualTo("IT-RP");
        assertThat(fiche.modifiable()).isTrue();
    }

    @Test
    @DisplayName("Liste filtrée par section et totaux par section, calculés par PostgreSQL")
    void rechercheEtTotaux() {
        vaccinsValides();
        ligneValidee(jeu.suiviSanitaire, jeu.produitsVeterinaires, jeu.ressourcesPropres, 2_500_000L);
        ligneValidee(jeu.achatVaccins, jeu.ventesBovins, null, 40_000_000L);
        connecte(CHEF_BUDGET);

        assertThat(adapter.lister(lignes2027(null)).content()).hasSize(3);
        assertThat(adapter.lister(lignes2027(SectionBudgetaire.PRODUITS)).content())
                .extracting(LigneBudgetaireOutput::natureCode).containsExactly("IT-7011");

        assertThat(adapter.totaliser(lignes2027(null))).containsExactly(
                new TotalSectionOutput(SectionBudgetaire.FONCTIONNEMENT, SensBudgetaire.DEPENSE, 2, 12_500_000L),
                new TotalSectionOutput(SectionBudgetaire.PRODUITS, SensBudgetaire.RECETTE, 1, 40_000_000L));
    }

    @Test
    @DisplayName("#236 — une recette d'investissement est totalisée en recette, pas avec les dépenses")
    void recetteDInvestissementTotaliseeEnRecette() {
        LocalDateTime maintenant = LocalDateTime.of(2026, 11, 30, 10, 0);
        UUID compte = UUID.randomUUID();
        em.persist(CompteEntity.builder().id(compte).code("IT1411").intitule("Subventions d'équipement").niveau(4)
                .createdAt(maintenant).updatedAt(maintenant).build());
        UUID subvention = UUID.randomUUID();
        em.persist(NatureBudgetaireEntity.builder().id(subvention).code("IT-1411").libelle("Subvention d'équipement")
                .section(SectionBudgetaire.INVESTISSEMENT).sens(SensBudgetaire.RECETTE).compteId(compte).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
        vaccinsValides();
        ligneValidee(jeu.achatVaccins, subvention, null, 30_000_000L);
        connecte(CHEF_BUDGET);

        assertThat(adapter.totaliser(lignes2027(null))).containsExactly(
                new TotalSectionOutput(SectionBudgetaire.FONCTIONNEMENT, SensBudgetaire.DEPENSE, 1, DIX_MILLIONS),
                new TotalSectionOutput(SectionBudgetaire.INVESTISSEMENT, SensBudgetaire.RECETTE, 1, 30_000_000L));
    }

    @Test
    @DisplayName("Ligne en double : refusée par l'application, doublon certain")
    void doublonRefuse() {
        vaccinsValides();
        connecte(CHEF_BUDGET);

        assertThatThrownBy(() -> adapter.initCreer(new CreerLigneInput(jeu.exercice2027, jeu.structureNdokayo,
                jeu.achatVaccins, jeu.produitsVeterinaires, jeu.ressourcesPropres, 5_000_000L)))
                .satisfies(e -> assertCode(e, "DOUBLON_CERTAIN"));
    }

    @Test
    @DisplayName("Ligne en double écrite sans passer par l'application : refusée par uk_budget_ligne_combinaison")
    void doublonRefuseParLaBase() {
        UUID id = vaccinsValides();
        LigneBudgetaireEntity existante = ligneRepository.findById(id).orElseThrow();

        assertThatThrownBy(() -> em.persistAndFlush(LigneBudgetaireEntity.builder().id(UUID.randomUUID())
                .exerciceId(existante.getExerciceId()).structureId(existante.getStructureId())
                .elementId(existante.getElementId()).natureId(existante.getNatureId())
                .creditInitial(1L).creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT)
                .build()))
                .isInstanceOf(PersistenceException.class)
                .hasStackTraceContaining("uk_budget_ligne_combinaison");
    }

    @Test
    @DisplayName("Crédit négatif écrit sans passer par l'application : refusé par ck_budget_ligne_credit")
    void creditNegatifRefuseParLaBase() {
        assertThatThrownBy(() -> em.persistAndFlush(LigneBudgetaireEntity.builder().id(UUID.randomUUID())
                .exerciceId(jeu.exercice2027).structureId(jeu.structureNdokayo).elementId(jeu.achatVaccins)
                .natureId(jeu.produitsVeterinaires).sourceId(jeu.ressourcesPropres).creditInitial(-1L)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build()))
                .isInstanceOf(PersistenceException.class)
                .hasStackTraceContaining("ck_budget_ligne_credit");
    }

    @Test
    @DisplayName("Un élément qui a un enfant actif ne porte pas de ligne")
    void elementNonTerminal() {
        connecte(CHEF_BUDGET);

        assertThatThrownBy(() -> adapter.initCreer(new CreerLigneInput(jeu.exercice2027, jeu.structureNdokayo,
                jeu.campagneVaccination, jeu.produitsVeterinaires, jeu.ressourcesPropres, DIX_MILLIONS)))
                .satisfies(e -> assertCode(e, "ELEMENT_NON_TERMINAL"));
    }

    @Test
    @DisplayName("Tâche créée sous une activité déjà budgétée : sa ligne est refusée (BRANCHE_DEJA_BUDGETEE)")
    void brancheDejaBudgetee() {
        ligneValidee(jeu.suiviSanitaire, jeu.produitsVeterinaires, jeu.ressourcesPropres, 2_500_000L);
        UUID tache = jeu.ajouterElement("IT-P01-A01-02-T01", NiveauProgrammatique.TACHE, jeu.suiviSanitaire);
        connecte(CHEF_BUDGET);

        assertThatThrownBy(() -> adapter.initCreer(new CreerLigneInput(jeu.exercice2027, jeu.structureNdokayo,
                tache, jeu.produitsVeterinaires, jeu.ressourcesPropres, DIX_MILLIONS)))
                .satisfies(e -> assertCode(e, "BRANCHE_DEJA_BUDGETEE"));
    }

    @Test
    @DisplayName("Exercice exécutoire et crédit ouvert : crédit ouvert = crédit initial, modification directe refusée")
    void ligneVerrouilleeSurUnExerciceExecutoire() {
        UUID id = vaccinsValides();
        jeu.exerciceA(EtatExercice.EXECUTOIRE);
        connecte(CHEF_BUDGET);
        assertThat(adapter.consulter(id).creditOuvert()).as("avant le mouvement d'ouverture").isZero();
        // L'ouverture rejoint la transaction de l'appelant : celle du test, ici.
        execution.ouvrir(new OperationInput("ouverture-2027-" + id, new PieceOrigine("BUDGET",
                "DECISION_EXECUTOIRE", "DE-2027"), null, List.of(new Imputation(id, DIX_MILLIONS)))).exigerAcceptee();

        LigneBudgetaireOutput fiche = adapter.consulter(id);
        assertThat(fiche.modifiable()).isFalse();
        assertThat(fiche.creditOuvert()).isEqualTo(DIX_MILLIONS);
        assertThat(fiche.disponible()).isEqualTo(DIX_MILLIONS);

        assertThatThrownBy(() -> adapter.initModifier(new ModifierLigneInput(id, jeu.ressourcesPropres, 12_000_000L)))
                .isInstanceOf(ConflitMetierException.class)
                .satisfies(e -> assertCode(e, "BUDGET_VERROUILLE"));
        assertThatThrownBy(() -> adapter.initSupprimer(new ChangerEtatInput(id, " ")))
                .satisfies(e -> assertCode(e, "MOTIF_OBLIGATOIRE"));
        assertThatThrownBy(() -> adapter.initSupprimer(new ChangerEtatInput(id, "Ligne en double")))
                .satisfies(e -> assertCode(e, "BUDGET_VERROUILLE"));
    }

    @Test
    @DisplayName("Usage des référentiels : bloquant sur un budget approuvé ou exécutoire, pas en préparation")
    void usageDesReferentiels() {
        vaccinsValides();
        assertThat(usage.natureUtilisee(jeu.produitsVeterinaires)).isFalse();
        assertThat(usage.elementUtilise(jeu.programme)).isFalse();

        jeu.exerciceA(EtatExercice.APPROUVE_CA);
        assertThat(usage.natureUtilisee(jeu.produitsVeterinaires))
                .as("approuvé, le budget attend sa décision exécutoire, qui refuserait la nature désactivée").isTrue();

        jeu.exerciceA(EtatExercice.EXECUTOIRE);

        assertThat(usage.natureUtilisee(jeu.produitsVeterinaires)).isTrue();
        assertThat(usage.structureUtilisee(jeu.structureNdokayo)).isTrue();
        assertThat(usage.sourceUtilisee(jeu.ressourcesPropres)).isTrue();
        assertThat(usage.elementUtilise(jeu.programme)).as("un ascendant de la tâche budgétée").isTrue();
        assertThat(usage.elementUtilise(jeu.suiviSanitaire)).as("une autre branche").isFalse();
        assertThat(usage.natureUtilisee(jeu.ventesBovins)).isFalse();
    }
}
