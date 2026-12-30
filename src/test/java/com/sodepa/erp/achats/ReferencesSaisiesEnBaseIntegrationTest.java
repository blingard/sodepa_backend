package com.sodepa.erp.achats;

import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LignesImputablesAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter.DisponibleTransitoire;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.Sexe;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Requêtes en base des références saisies : une ligne budgétaire se retrouve
 * par ses codes (exercice non clos seulement) ; les employés saisissables en
 * paie sont les actifs, filtrés par matricule, nom ou prénom normalisés.
 */
@Import(LignesImputablesAdapter.class)
class ReferencesSaisiesEnBaseIntegrationTest extends PostgresIntegrationTest {

    private static final Instant MAINTENANT = Instant.parse("2026-11-30T09:00:00Z");

    @Autowired private JdbcTemplate jdbc;
    @Autowired private TestEntityManager em;
    @Autowired private ExerciceBudgetaireRepository exercices;
    @Autowired private StructureBudgetaireRepository structures;
    @Autowired private LigneBudgetaireRepository lignes;
    @Autowired private NatureBudgetaireRepository natures;
    @Autowired private ElementProgrammatiqueRepository elements;
    @Autowired private EmployeRepository employes;
    @Autowired private LignesImputablesAdapter imputables;
    @MockitoBean private PerimetreBudgetaire perimetre;
    @MockitoBean private DisponibleTransitoire disponibleTransitoire;

    @BeforeEach
    void toutesLesStructures() {
        when(perimetre.courant()).thenReturn(new Perimetre(true, Set.of()));
    }

    @Test
    @DisplayName("ligne budgétaire : élément × nature (ou unité × élément × nature, ou identifiant) d'un exercice non clos")
    void ligneParSesCodes() {
        jdbc.execute("SET session_replication_role = replica");
        UniteOrganisationnelleEntity unite = em.persistAndFlush(UniteOrganisationnelleEntity.builder().id(UUID.randomUUID())
                .code("DAF-ESSAI").intitule("Direction essai").typeUnite(TypeUniteOrganisationnelle.values()[0])
                .materializedPath("/DAF-ESSAI/").dateCreation(LocalDate.of(2026, 1, 1)).build());
        UUID ouvert = exercice(2091, EtatExercice.EXECUTOIRE);
        UUID clos = exercice(2090, EtatExercice.CLOS);
        UUID structure = UUID.randomUUID();
        structures.saveAndFlush(StructureBudgetaireEntity.builder().id(structure).uniteId(unite.getId())
                .ordonnateurPosteId(UUID.randomUUID()).serviceEngagementUniteId(UUID.randomUUID()).actif(true)
                .creePar("maker").creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT).build());
        UUID element = UUID.randomUUID();
        elements.saveAndFlush(ElementProgrammatiqueEntity.builder().id(element).code("P91-A01-01-T01").libelle("Tâche essai")
                .niveau(NiveauProgrammatique.values()[0]).responsableId(UUID.randomUUID())
                .actif(true).creePar("maker").creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT).build());
        UUID nature = nature("NAT-2091-0001");
        UUID natureClose = nature("NAT-2090-0001");
        UUID ligne = ligne(ouvert, structure, element, nature);
        ligne(clos, structure, element, natureClose);
        UUID recette = ligne(ouvert, structure, element, nature("NAT-2091-0070", SensBudgetaire.RECETTE));

        assertThat(imputables.existe("P91-A01-01-T01 × NAT-2091-0001")).isTrue();
        assertThat(imputables.existe(" p91a01 01 t01 / nat 2091 0001 ")).as("casse, espaces, ponctuation").isTrue();
        assertThat(imputables.existe("DAF-ESSAI P91-A01-01-T01 × NAT-2091-0001")).as("précédée de l'unité").isTrue();
        assertThat(imputables.existe(ligne.toString().toUpperCase())).as("identifiant").isTrue();
        assertThat(imputables.existe("P91-A01-01-T01 × NAT-2090-0001")).as("exercice clos").isFalse();
        assertThat(imputables.existe("P91-A01-01-T01")).as("élément seul").isFalse();
        assertThat(imputables.existe("6011 carburant")).isFalse();
        assertThat(imputables.existe("P91-A01-01-T01 × NAT-2091-0070")).as("recette").isFalse();
        assertThat(imputables.compter(recette.toString())).as("recette").isZero();
        assertThat(imputables.imputable(recette)).as("recette").isEmpty();

        assertThat(imputables.rechercher(" p91 a01 ")).extracting(l -> l.id()).as("codes compactés").containsExactly(ligne);
        assertThat(imputables.rechercher("TACHE essai")).extracting(l -> l.id()).as("libellés normalisés").containsExactly(ligne);
        assertThat(imputables.rechercher("daf-essai p91")).extracting(l -> l.id()).as("unité").containsExactly(ligne);
        assertThat(imputables.rechercher("NAT-2090")).as("exercice clos").isEmpty();
        assertThat(imputables.rechercher(null)).extracting(l -> l.id()).contains(ligne);
        var trouvee = imputables.rechercher("p91a0101t01").getFirst();
        assertThat(trouvee.reference()).isEqualTo("P91-A01-01-T01 × NAT-2091-0001");
        assertThat(trouvee.exercice()).isEqualTo(2091);
        assertThat(trouvee.libelle()).isEqualTo("DAF-ESSAI — Tâche essai / Nature NAT-2091-0001");
        assertThat(imputables.existe(trouvee.reference())).as("la référence rendue est acceptée").isTrue();
        jdbc.execute("SET session_replication_role = origin");
    }

    @Test
    @DisplayName("ligne budgétaire : référence ambiguë comptée (deux structures), ligne choisie par identifiant si son exercice est ouvert")
    void ligneAmbigueEtLigneChoisie() {
        jdbc.execute("SET session_replication_role = replica");
        UUID ouvert = exercice(2093, EtatExercice.EXECUTOIRE);
        UUID clos = exercice(2092, EtatExercice.CLOS);
        UUID element = UUID.randomUUID();
        elements.saveAndFlush(ElementProgrammatiqueEntity.builder().id(element).code("P93-A01-01-T01").libelle("Tâche ambiguë")
                .niveau(NiveauProgrammatique.values()[0]).responsableId(UUID.randomUUID())
                .actif(true).creePar("maker").creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT).build());
        UUID nature = nature("NAT-2093-0001");
        UUID dg = structure("DG-AMB");
        UUID daf = structure("DAF-AMB");
        UUID ligneDg = ligne(ouvert, dg, element, nature);
        ligne(ouvert, daf, element, nature);
        UUID ligneClose = ligne(clos, dg, element, nature);

        assertThat(imputables.compter("P93-A01-01-T01 × NAT-2093-0001")).as("deux structures, même codes").isEqualTo(2L);
        assertThat(imputables.compter("DG-AMB P93-A01-01-T01 × NAT-2093-0001")).as("précédée de l'unité").isEqualTo(1L);
        assertThat(imputables.compter(ligneDg.toString())).as("identifiant").isEqualTo(1L);
        assertThat(imputables.compter("6011 carburant")).isZero();
        assertThat(imputables.compter("  ")).isZero();

        var choisie = imputables.imputable(ligneDg).orElseThrow();
        assertThat(choisie.reference()).isEqualTo("P93-A01-01-T01 × NAT-2093-0001");
        assertThat(choisie.libelle()).startsWith("DG-AMB — ");
        assertThat(choisie.exercice()).isEqualTo(2093);
        assertThat(imputables.imputable(ligneClose)).as("exercice clos").isEmpty();
        assertThat(imputables.ligne(ligneClose)).as("exercice clos, pour l'affichage").get()
                .extracting(l -> l.exercice()).isEqualTo(2092);
        assertThat(imputables.ligne(UUID.randomUUID())).isEmpty();
        assertThat(imputables.imputable(UUID.randomUUID())).isEmpty();
        assertThat(imputables.imputable(null)).isEmpty();
        jdbc.execute("SET session_replication_role = origin");
    }

    private UUID structure(String codeUnite) {
        UniteOrganisationnelleEntity unite = em.persistAndFlush(UniteOrganisationnelleEntity.builder().id(UUID.randomUUID())
                .code(codeUnite).intitule("Unité " + codeUnite).typeUnite(TypeUniteOrganisationnelle.values()[0])
                .materializedPath("/" + codeUnite + "/").dateCreation(LocalDate.of(2026, 1, 1)).build());
        UUID structure = UUID.randomUUID();
        structures.saveAndFlush(StructureBudgetaireEntity.builder().id(structure).uniteId(unite.getId())
                .ordonnateurPosteId(UUID.randomUUID()).serviceEngagementUniteId(UUID.randomUUID()).actif(true)
                .creePar("maker").creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT).build());
        return structure;
    }

    @Test
    @DisplayName("employés saisissables en paie : actifs seulement, filtre normalisé, jokers LIKE échappés, au plus la limite")
    void employesSaisissables() {
        employe("ESS-PAIE-0001", "ZOGBESSOU", "Jéan", StatutActivite.EN_FONCTION);
        employe("ESS-PAIE-0002", "Zogbessou", "Paul", StatutActivite.EN_ESSAI);
        employe("ESS-PAIE-0003", "Zogbessou", "Ancien", StatutActivite.DEMISSION);
        employe("ESS-PAIE-0004", "Ywandji", "Awa", StatutActivite.EN_FONCTION);

        assertThat(matricules(employes.saisissablesEnPaie(CleMetier.normaliser("  zogbéssou "), 50)))
                .containsExactlyInAnyOrder("ESS-PAIE-0001", "ESS-PAIE-0002");
        assertThat(matricules(employes.saisissablesEnPaie(CleMetier.normaliser("jean ZOGBESSOU"), 50)))
                .containsExactly("ESS-PAIE-0001");
        assertThat(matricules(employes.saisissablesEnPaie(CleMetier.normaliser("ess-paie-0004"), 50)))
                .containsExactly("ESS-PAIE-0004");
        assertThat(employes.saisissablesEnPaie("\\%", 50)).as("joker échappé").isEmpty();
        assertThat(employes.saisissablesEnPaie("ess-paie", 2)).hasSize(2);
        Object[] rang = employes.saisissablesEnPaie("ess-paie-0004", 50).getFirst();
        assertThat(rang).hasSize(4);
        assertThat(rang[2]).isEqualTo("Ywandji");
        assertThat(rang[3]).isEqualTo("Awa");
    }

    private UUID exercice(int annee, EtatExercice etat) {
        UUID id = UUID.randomUUID();
        boolean clos = etat == EtatExercice.CLOS;
        exercices.saveAndFlush(ExerciceBudgetaireEntity.builder().id(id).annee(annee).etat(etat)
                .dateDebut(LocalDate.of(annee, 1, 1)).dateFin(LocalDate.of(annee, 12, 31)).creePar("maker")
                .creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT)
                // Hors préparation, l'exercice porte sa résolution et sa décision (contraintes CHECK).
                .resolutionCaReference("RES-" + annee).resolutionCaDate(LocalDate.of(annee - 1, 12, 1))
                .resolutionCaDocumentId(UUID.randomUUID())
                .decisionExecutoireReference("DEC-" + annee).decisionExecutoireDate(LocalDate.of(annee - 1, 12, 15))
                .decisionExecutoireDocumentId(UUID.randomUUID())
                .closPar(clos ? "dg" : null).closLe(clos ? MAINTENANT : null).creditsAnnules(clos ? 0L : null).build());
        return id;
    }

    private UUID nature(String code) {
        return nature(code, SensBudgetaire.DEPENSE);
    }

    private UUID nature(String code, SensBudgetaire sens) {
        UUID id = UUID.randomUUID();
        natures.saveAndFlush(NatureBudgetaireEntity.builder().id(id).code(code).libelle("Nature " + code)
                .section(SectionBudgetaire.FONCTIONNEMENT).sens(sens).compteId(UUID.randomUUID())
                .actif(true).creePar("maker").creeLe(MAINTENANT).validePar("checker").valideLe(MAINTENANT).build());
        return id;
    }

    private UUID ligne(UUID exercice, UUID structure, UUID element, UUID nature) {
        UUID id = UUID.randomUUID();
        lignes.saveAndFlush(LigneBudgetaireEntity.builder().id(id).exerciceId(exercice).structureId(structure)
                .elementId(element).natureId(nature).creditInitial(1L).creePar("maker").creeLe(MAINTENANT)
                .validePar("checker").valideLe(MAINTENANT).build());
        return id;
    }

    private void employe(String matricule, String nom, String prenom, StatutActivite statut) {
        em.persistAndFlush(EmployeEntity.builder().id(UUID.randomUUID()).matricule(matricule).nom(nom).prenom(prenom)
                .sexe(Sexe.values()[0]).dateNaissance(LocalDate.of(1990, 1, 1)).dateEmbauche(LocalDate.of(2020, 1, 1))
                .statutActivite(statut).build());
    }

    private static List<String> matricules(List<Object[]> rangs) {
        return rangs.stream().map(r -> (String) r[1]).toList();
    }
}
