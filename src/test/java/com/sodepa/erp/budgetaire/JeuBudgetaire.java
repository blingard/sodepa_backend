package com.sodepa.erp.budgetaire;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.CategorieConvention;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.BudgetaireIntegrationTest.CHEF_BUDGET;
import static com.sodepa.erp.budgetaire.BudgetaireIntegrationTest.MAINTENANT;
import static com.sodepa.erp.budgetaire.BudgetaireIntegrationTest.VALIDATEUR;

/**
 * Le budget du guide, en base : le ranch de Ndokayo, le programme P01 jusqu'à
 * la tâche « achat des vaccins », deux natures (produits vétérinaires, ventes
 * de bovins), les ressources propres, et l'exercice 2027 en préparation.
 *
 * <p>
 * Les référentiels sont écrits directement, comme s'ils avaient franchi le
 * maker-checker : chaque test exerce le circuit de l'objet qu'il vise, pas
 * celui de ses dépendances. Les identifiants sont tirés à chaque instance ;
 * la transaction du test est annulée à la fin.
 * </p>
 */
public final class JeuBudgetaire {

    public final UUID ndokayo = UUID.randomUUID();
    public final UUID serviceEngagement = UUID.randomUUID();
    public final UUID structureNdokayo = UUID.randomUUID();
    public final UUID exercice2027 = UUID.randomUUID();

    public final UUID programme = UUID.randomUUID();
    public final UUID action = UUID.randomUUID();
    public final UUID campagneVaccination = UUID.randomUUID();
    public final UUID achatVaccins = UUID.randomUUID();
    /** Activité sans tâche : elle porte elle-même ses crédits. */
    public final UUID suiviSanitaire = UUID.randomUUID();

    public final UUID produitsVeterinaires = UUID.randomUUID();
    public final UUID ventesBovins = UUID.randomUUID();
    public final UUID ressourcesPropres = UUID.randomUUID();

    private final TestEntityManager em;

    private JeuBudgetaire(TestEntityManager em) {
        this.em = em;
    }

    /** Écrit le jeu complet et vide le cache de premier niveau. */
    public static JeuBudgetaire enBase(TestEntityManager em) {
        JeuBudgetaire jeu = new JeuBudgetaire(em);
        jeu.organigramme();
        jeu.nomenclature();
        jeu.naturesEtSources();
        jeu.exercice();
        em.flush();
        em.clear();
        return jeu;
    }

    /** Passe l'exercice 2027 dans l'état donné, en attendant les routes de US-BUD-102 et 103. */
    public void exerciceA(EtatExercice etat) {
        ExerciceBudgetaireEntity exercice = em.find(ExerciceBudgetaireEntity.class, exercice2027);
        exercice.setEtat(etat);
        em.flush();
        em.clear();
    }

    /** Ajoute un élément sous un parent existant, tel qu'un maker-checker validé le laisserait. */
    public UUID ajouterElement(String code, NiveauProgrammatique niveau, UUID parent) {
        UUID id = UUID.randomUUID();
        element(id, code, niveau, parent);
        em.flush();
        em.clear();
        return id;
    }

    private void organigramme() {
        em.persist(UniteOrganisationnelleEntity.builder().id(ndokayo).code("IT_NDOKAYO").intitule("Ranch de Ndokayo")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION).materializedPath("/IT_NDOKAYO")
                .dateCreation(LocalDate.of(2000, 1, 1)).build());
        em.persist(UniteOrganisationnelleEntity.builder().id(serviceEngagement).code("IT_CSAFC_NDOKAYO")
                .intitule("CSAFC du ranch de Ndokayo").typeUnite(TypeUniteOrganisationnelle.DIRECTION)
                .materializedPath("/IT_NDOKAYO/IT_CSAFC_NDOKAYO").dateCreation(LocalDate.of(2000, 1, 1)).build());
        UUID duo = UUID.randomUUID();
        em.persist(PosteEntity.builder().id(duo).codePoste("IT_DUO_NDOKAYO").intitule("DUO du ranch de Ndokayo")
                .uniteOrganisationnelle(em.find(UniteOrganisationnelleEntity.class, ndokayo))
                .categorieConvention(CategorieConvention.CADRE_DIRIGEANT).build());
        em.persist(StructureBudgetaireEntity.builder().id(structureNdokayo).uniteId(ndokayo).ordonnateurPosteId(duo)
                .serviceEngagementUniteId(serviceEngagement).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
    }

    private void nomenclature() {
        element(programme, "IT-P01", NiveauProgrammatique.PROGRAMME, null);
        element(action, "IT-P01-A01", NiveauProgrammatique.ACTION, programme);
        element(campagneVaccination, "IT-P01-A01-01", NiveauProgrammatique.ACTIVITE, action);
        element(achatVaccins, "IT-P01-A01-01-T01", NiveauProgrammatique.TACHE, campagneVaccination);
        element(suiviSanitaire, "IT-P01-A01-02", NiveauProgrammatique.ACTIVITE, action);
    }

    private void element(UUID id, String code, NiveauProgrammatique niveau, UUID parent) {
        em.persist(ElementProgrammatiqueEntity.builder().id(id).code(code).libelle("Élément " + code).niveau(niveau)
                .parentId(parent).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
    }

    private void naturesEtSources() {
        UUID compte6043 = compte("IT6043", "Produits vétérinaires");
        UUID compte7011 = compte("IT7011", "Ventes de bovins");
        em.persist(NatureBudgetaireEntity.builder().id(produitsVeterinaires).code("IT-6043")
                .libelle("Produits vétérinaires").section(SectionBudgetaire.FONCTIONNEMENT).sens(SensBudgetaire.DEPENSE)
                .compteId(compte6043).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
        em.persist(NatureBudgetaireEntity.builder().id(ventesBovins).code("IT-7011")
                .libelle("Ventes de bovins").section(SectionBudgetaire.PRODUITS).sens(SensBudgetaire.RECETTE)
                .compteId(compte7011).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
        em.persist(SourceFinancementEntity.builder().id(ressourcesPropres).code("IT-RP").libelle("Ressources propres")
                .type(TypeSourceFinancement.RESSOURCES_PROPRES).actif(true)
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
    }

    private UUID compte(String code, String intitule) {
        UUID id = UUID.randomUUID();
        LocalDateTime maintenant = LocalDateTime.of(2026, 11, 30, 10, 0);
        em.persist(CompteEntity.builder().id(id).code(code).intitule(intitule).niveau(4)
                .createdAt(maintenant).updatedAt(maintenant).build());
        return id;
    }

    private void exercice() {
        em.persist(ExerciceBudgetaireEntity.builder().id(exercice2027).annee(2027).etat(EtatExercice.EN_PREPARATION)
                .dateDebut(LocalDate.of(2027, 1, 1)).dateFin(LocalDate.of(2027, 12, 31))
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build());
    }
}
